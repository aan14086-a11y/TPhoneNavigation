package eu.tphone.navigation;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.Toast;

public final class NavService extends AccessibilityService {
    private static final int[] ACTIONS = {GLOBAL_ACTION_RECENTS, GLOBAL_ACTION_HOME, GLOBAL_ACTION_BACK};
    private static final String ENABLED = "confirmed";
    // Both components run in the default process, on its main thread.
    private static NavService current;
    static NavService current() { return current; }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable expire = () -> {
        if (this.deadline != 0) stopPanel("Zkouška skončila. Původní tlačítka jsou zpět.");
    };
    private final Runnable refresh = this::refreshBar;
    private WindowManager windows;
    private NavRow bar;
    private int measuredHeight;
    private long deadline;
    private boolean keep;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) removeBar();
            else refreshBar();
        }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (current == this) return;
        windows = getSystemService(WindowManager.class);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, filter);
        current = this;
        keep = getSharedPreferences("navigation", MODE_PRIVATE).getBoolean(ENABLED, false);
        measuredHeight = getSharedPreferences("navigation", MODE_PRIVATE).getInt("height", 0);
        refreshBar();
    }

    void setHaptics(boolean enabled) {
        if (bar == null) return;
        for (int i = 0; i < bar.getChildCount(); i++) {
            bar.getChildAt(i).setHapticFeedbackEnabled(enabled);
        }
    }

    void setSpacing(int deltaDp) {
        if (bar != null) bar.setDelta(deltaDp);
    }

    boolean confirmed() { return keep; }
    boolean visible() { return bar != null; }
    int secondsLeft() {
        return (int)Math.max(0, (deadline - SystemClock.elapsedRealtime() + 999) / 1000);
    }

    void tryPanel(int pixels) {
        if (keep || deadline != 0 || !validHeight(pixels)) return;
        measuredHeight = pixels;
        deadline = SystemClock.elapsedRealtime() + 30000L;
        ui.postDelayed(expire, 30000L);
        refreshBar();
        if (bar == null && deadline != 0) {
            stopPanel("Na tomto displeji nelze bezpečně umístit lištu.");
        }
    }

    void confirm() {
        if (bar == null || secondsLeft() == 0) return;
        ui.removeCallbacks(expire);
        deadline = 0;
        keep = true;
        getSharedPreferences("navigation", MODE_PRIVATE).edit()
                .putBoolean(ENABLED, true).putInt("height", measuredHeight).apply();
    }

    void stopPanel(String message) {
        keep = false;
        deadline = 0;
        ui.removeCallbacks(expire);
        getSharedPreferences("navigation", MODE_PRIVATE).edit().remove(ENABLED).remove("height").apply();
        removeBar();
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    boolean validHeight(int px) {
        float dp = px / getResources().getDisplayMetrics().density;
        return dp >= 32 && dp <= 72;
    }

    private void refreshBar() {
        if (current != this) return;
        if (deadline != 0 && secondsLeft() == 0) {
            expire.run();
            return;
        }
        if ((!keep && deadline == 0) || !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()
                || getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
            removeBar();
            return;
        }
        int height = measuredHeight;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsets insets = windows.getCurrentWindowMetrics().getWindowInsets();
            int type = WindowInsets.Type.navigationBars();
            int stable = insets.getInsetsIgnoringVisibility(type).bottom;
            // Some devices provide no navbar insets to windows above SystemUI.
            // There the only allowed fallback is the size seen by the setup activity.
            if (stable > 0) height = insets.getInsets(type).bottom;
        }
        if (!validHeight(height)) {
            removeBar();
            return;
        }
        if (bar != null && bar.getLayoutParams().height == height) return;
        removeBar();
        NavRow row = new NavRow(this, false);
        row.setBackgroundColor(0xFF10151A);
        for (int i = 0; i < ACTIONS.length; i++) {
            NavKey key = new NavKey(this, i, false);
            final int action = ACTIONS[i];
            key.setOnClickListener(v -> {
                if (!performGlobalAction(action)) {
                    stopPanel("Android akci odmítl. Obnovena původní tlačítka.");
                }
            });
            if (action == GLOBAL_ACTION_HOME) {
                key.setOnLongClickListener(v -> {
                    stopPanel("Obnovena původní tlačítka.");
                    return true;
                });
            }
            row.addView(key, new LinearLayout.LayoutParams(0, -1, 1f));
        }

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        params.setTitle("T Phone Navigation");
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        if (Build.VERSION.SDK_INT >= 30) params.setFitInsetsTypes(0);
        else row.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        row.setOnApplyWindowInsetsListener((v, insets) -> {
            ui.removeCallbacks(refresh);
            ui.post(refresh);
            return insets;
        });
        try {
            windows.addView(row, params);
            bar = row;
            row.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> row.post(() -> {
                if (bar != row || Build.VERSION.SDK_INT < 30 || row.getHeight() == 0) return;
                int[] pos = new int[2];
                row.getLocationOnScreen(pos);
                int bottom = windows.getCurrentWindowMetrics().getBounds().bottom;
                if (Math.abs(pos[1] + row.getHeight() - bottom) > 2) {
                    stopPanel("Android posunul lištu mimo spodní okraj. Obnovena původní tlačítka.");
                }
            }));
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException
                 | SecurityException ex) {
            stopPanel("Android nepovolil zobrazení lišty.");
        }
    }

    private void removeBar() {
        ui.removeCallbacks(refresh);
        LinearLayout old = bar;
        bar = null;
        if (old != null) windows.removeView(old);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (current != this) return;
        removeBar();
        ui.postDelayed(refresh, 200);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent ignored) {}
    @Override public void onInterrupt() {}

    @Override public boolean onUnbind(Intent intent) {
        stopPanel(null);
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        if (current == this) {
            current = null;
            unregisterReceiver(screen);
        }
        ui.removeCallbacksAndMessages(null);
        removeBar();
        super.onDestroy();
    }
}
