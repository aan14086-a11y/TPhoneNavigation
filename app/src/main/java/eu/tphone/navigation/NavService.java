package eu.tphone.navigation;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.view.Display;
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
    private DisplayManager displays;
    private int displayState = Display.STATE_UNKNOWN;
    private int pendingChecks;
    private int attachFailures;

    // Screen broadcasts can arrive while the keyguard is still showing or before
    // SystemUI has recalculated insets. Never treat these transient states as opt-out.
    private void stateChanged() {
        if (current != this) return;
        pendingChecks = 0;
        attachFailures = 0;
        scheduleRefresh(0);
    }

    private void scheduleRefresh(long delay) {
        ui.removeCallbacks(refresh);
        if (current == this && (keep || deadline != 0)) ui.postDelayed(refresh, delay);
    }

    private void retryWhenReady() {
        removeBar();
        // These delayed callbacks do not wake the device. Stop once the bar is
        // attached. Slow down when the user leaves the screen on at the lock screen.
        scheduleRefresh(Math.min(2000L, 100L << Math.min(5, pendingChecks++)));
    }

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { onDisplayChanged(id); }
        @Override public void onDisplayRemoved(int id) {
            if (id == Display.DEFAULT_DISPLAY) {
                displayState = Display.STATE_UNKNOWN;
                removeBar();
            }
        }
        @Override public void onDisplayChanged(int id) {
            if (current != NavService.this || id != Display.DEFAULT_DISPLAY) return;
            Display display = displays.getDisplay(id);
            int next = display == null ? Display.STATE_UNKNOWN : display.getState();
            if (displayState == next) return;
            displayState = next;
            if (next == Display.STATE_ON) stateChanged();
            else removeBar();
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) removeBar();
            else stateChanged();
        }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (current == this) {
            removeBar();
            stateChanged();
            return;
        }
        windows = getSystemService(WindowManager.class);
        displays = getSystemService(DisplayManager.class);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_USER_UNLOCKED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, filter);
        current = this;
        displays.registerDisplayListener(displayListener, ui);
        keep = getSharedPreferences("navigation", MODE_PRIVATE).getBoolean(ENABLED, false);
        measuredHeight = getSharedPreferences("navigation", MODE_PRIVATE).getInt("height", 0);
        stateChanged();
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
        pendingChecks = 0;
        attachFailures = 0;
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
        if ((!keep && deadline == 0)
                || getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
            removeBar();
            return;
        }
        Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null || display.getState() != Display.STATE_ON
                || !getSystemService(PowerManager.class).isInteractive()) {
            removeBar();
            // The display listener or SCREEN_ON will restart checks after sleep.
            if (pendingChecks++ < 3) scheduleRefresh(200);
            return;
        }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard.isKeyguardLocked() || keyguard.isDeviceLocked()) {
            retryWhenReady();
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
            if (height == 0) retryWhenReady();
            else removeBar();
            return;
        }
        pendingChecks = 0;
        if (bar != null && bar.isAttachedToWindow() && bar.getLayoutParams().height == height) return;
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
            if (bar == row) scheduleRefresh(0);
            return insets;
        });
        try {
            windows.addView(row, params);
            bar = row;
            row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {}
                @Override public void onViewDetachedFromWindow(View v) {
                    if (bar != row) return;
                    bar = null;
                    retryWindow("Android odpojil navigační lištu.");
                }
            });
            row.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> row.post(() -> {
                if (bar != row || Build.VERSION.SDK_INT < 30 || row.getHeight() == 0) return;
                int[] pos = new int[2];
                row.getLocationOnScreen(pos);
                int bottom = windows.getCurrentWindowMetrics().getBounds().bottom;
                if (Math.abs(pos[1] + row.getHeight() - bottom) > 2) {
                    retryWindow("Android posunul lištu mimo spodní okraj.");
                } else {
                    attachFailures = 0;
                }
            }));
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException
                 | SecurityException ex) {
            retryWindow("Android nepovolil zobrazení lišty.");
        }
    }

    private void retryWindow(String message) {
        removeBar();
        if (current != this) return;
        if (!keep) {
            stopPanel(message);
        } else if (attachFailures++ < 5) {
            scheduleRefresh(125L << attachFailures);
        } else {
            // Leave the system controls available. Retry on the next unlock.
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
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
        pendingChecks = 0;
        attachFailures = 0;
        scheduleRefresh(200);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent ignored) {}
    @Override public void onInterrupt() {}

    private void disconnect() {
        // Unbinding (including shutdown) is not a request to forget a confirmed bar.
        // Never persist a trial or re-enable a disabled accessibility service.
        if (current == this) {
            current = null;
            displays.unregisterDisplayListener(displayListener);
            unregisterReceiver(screen);
        }
        deadline = 0;
        ui.removeCallbacksAndMessages(null);
        removeBar();
    }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }
}
