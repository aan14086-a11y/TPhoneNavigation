package eu.tphone.navigation;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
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
import java.util.Locale;
import eu.tphone.navigation.NavRow.Skin;

public final class NavService extends AccessibilityService {
    private static final int[] ACTIONS = {GLOBAL_ACTION_RECENTS, GLOBAL_ACTION_HOME, GLOBAL_ACTION_BACK};
    private static final String ENABLED = "confirmed";
    // Both components run in the default process, on its main thread.
    private static NavService current;
    static NavService current() { return current; }

    private final Handler ui = Handler.createAsync(Looper.getMainLooper());
    private final Runnable expire = () -> {
        if (this.deadline != 0) stopPanel("Zkouška skončila. Lišta je vypnutá.");
    };
    private final Runnable refresh = this::refreshBar;
    private int liftDp;
    private WindowManager windows;
    private NavRow bar;
    private boolean parked;
    private int barDensity;
    private int measuredHeight;
    private long deadline;
    private boolean keep;
    private DisplayManager displays;
    private KeyguardManager keyguard;
    private PowerManager power;
    private int displayState = Display.STATE_UNKNOWN;
    private int pendingChecks;
    private int attachFailures;
    static final String COLORS = "tphoneColors";
    private boolean colors;
    private Skin scene;
    private long appEnteredAt;

    // Screen broadcasts can arrive while the keyguard is still showing or before
    // SystemUI has recalculated insets. Never treat these transient states as opt-out.
    private void stateChanged() {
        if (current != this) return;
        pendingChecks = 0;
        attachFailures = 0;
        ui.removeCallbacks(refresh);
        if (keep || deadline != 0) refreshBar();
    }

    private void scheduleRefresh(long delay) {
        ui.removeCallbacks(refresh);
        if (current == this && (keep || deadline != 0)) ui.postDelayed(refresh, delay);
    }

    private void retryWhenReady(boolean waitingForUnlock) {
        suspendBar();
        int n = pendingChecks++;
        // A swipe may start several seconds after wake. Keep the fallback
        // responsive during that interval even if SystemUI delays USER_PRESENT.
        // Only a warm, locked, interactive display gets these short checks.
        if (waitingForUnlock && parked) {
            scheduleRefresh(n < 12 ? 16L : n < 220 ? 40L : n < 340 ? 150L : 750L);
        } else {
            scheduleRefresh(n < 8 ? 16L : Math.min(2000L, 40L << Math.min(6, n - 8)));
        }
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
            else if (display == null) removeBar();
            else suspendBar();
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) suspendBar();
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
        keyguard = getSystemService(KeyguardManager.class);
        power = getSystemService(PowerManager.class);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_USER_UNLOCKED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        // Only protected OS broadcasts belong in this filter. USER_PRESENT can
        // originate from SystemUI's own UID. Always recheck the actual keyguard.
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, RECEIVER_EXPORTED);
        else registerReceiver(screen, filter);
        current = this;
        displays.registerDisplayListener(displayListener, ui);
        keep = getSharedPreferences("navigation", MODE_PRIVATE).getBoolean(ENABLED, false);
        measuredHeight = getSharedPreferences("navigation", MODE_PRIVATE).getInt("height", 0);
        liftDp = getSharedPreferences("navigation", MODE_PRIVATE).getInt(NavRow.LIFT, 0);
        colors = getSharedPreferences("navigation", MODE_PRIVATE).getBoolean(COLORS, true);
        stateChanged();
    }

    void useColors(boolean enabled) {
        colors = enabled;
        scene = Skin.SETUP;
        syncEvents();
        paintBar();
    }

    void inSetup() {
        scene = Skin.SETUP;
        appEnteredAt = SystemClock.uptimeMillis();
        paintBar();
    }

    private void paintBar() {
        if (bar == null || bar.gestures()) return;
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bar.setSkin(colors && scene != null ? scene : night ? Skin.DARK : Skin.LIGHT);
    }

    private void syncEvents() {
        if (current != this) return;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        int types = colors && bar != null && !bar.gestures()
                ? AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED : 0;
        if (types == info.eventTypes) return;
        info.eventTypes = types;
        info.notificationTimeout = 0;
        setServiceInfo(info);
    }

    void setLift(int dp) {
        liftDp = dp;
        if (bar != null && bar.gestures()) scheduleRefresh(0);
    }

    void setOutline(boolean enabled) {
        if (bar == null) return;
        for (int i = 0; i < bar.getChildCount(); ++i) {
            ((NavKey) bar.getChildAt(i)).setOutline(enabled);
        }
    }

    void setHaptics(boolean enabled) {
        if (bar == null) return;
        for (int i = 0; i < bar.getChildCount(); i++) {
            bar.getChildAt(i).setHapticFeedbackEnabled(enabled);
        }
    }

    void setSpacing(int deltaDp) {
        if (bar != null) {
            bar.setDelta(deltaDp);
            if (bar.gestures()) resizeGestureRow();
        }
    }

    private int screenWidth() {
        return Build.VERSION.SDK_INT >= 30 ? windows.getCurrentWindowMetrics().getBounds().width()
                : getResources().getDisplayMetrics().widthPixels;
    }

    private void resizeGestureRow() {
        WindowManager.LayoutParams params = (WindowManager.LayoutParams) bar.getLayoutParams();
        int width = bar.windowWidth(screenWidth());
        if (params.width == width) return;
        params.width = width;
        try {
            windows.updateViewLayout(bar, params);
        } catch (IllegalArgumentException | WindowManager.BadTokenException
                 | WindowManager.InvalidDisplayException | SecurityException ex) {
            retryWindow("Android odpojil navigační lištu.");
        }
    }

    boolean confirmed() { return keep; }
    boolean visible() { return bar != null && !parked; }
    int secondsLeft() {
        return (int)Math.max(0, (deadline - SystemClock.elapsedRealtime() + 999) / 1000);
    }

    void tryPanel(int pixels) {
        if (keep || deadline != 0 || !validHeight(pixels)) return;
        pendingChecks = 0;
        attachFailures = 0;
        measuredHeight = pixels;
        scene = Skin.SETUP;
        deadline = SystemClock.elapsedRealtime() + 30000L;
        ui.postDelayed(expire, 30000L);
        refreshBar();
        if (bar == null && deadline != 0) {
            stopPanel("Na tomto displeji nelze bezpečně umístit lištu.");
        }
    }

    void confirm() {
        if (!visible() || secondsLeft() == 0) return;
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
        return dp >= 18 && dp <= 72;
    }

    void rememberInset(int pixels) {
        if (!keep || !validHeight(pixels) || measuredHeight == pixels) return;
        measuredHeight = pixels;
        getSharedPreferences("navigation", MODE_PRIVATE).edit().putInt("height", pixels).apply();
        scheduleRefresh(0);
    }

    private boolean interactive() {
        Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
        return display != null && display.getState() == Display.STATE_ON && power.isInteractive();
    }

    private boolean unlocked() {
        return !keyguard.isKeyguardLocked() && !keyguard.isDeviceLocked();
    }

    private boolean canUse(NavRow row) {
        return current == this && bar == row && visible() && interactive() && unlocked();
    }

    private void onKeyClick(NavRow row, int action) {
        if (!canUse(row)) return;
        if (!performGlobalAction(action)) {
            stopPanel("Android akci odmítl. Lišta je vypnutá.");
        } else if (colors && !row.gestures()) {
            appEnteredAt = 0;
            if (action == GLOBAL_ACTION_HOME) scene = Skin.HOME;
            else if (action == GLOBAL_ACTION_RECENTS) scene = null;
            paintBar();
        }
    }

    // Keep only an already confirmed window warm. A trial is still disposable.
    // Never leave an invisible touch target over the system controls.
    private void suspendBar() {
        ui.removeCallbacks(refresh);
        if (keep && bar != null && bar.isAttachedToWindow()) setParked(true);
        else removeBar();
    }

    private void setParked(boolean hide) {
        if (parked == hide) return;
        NavRow row = bar;
        WindowManager.LayoutParams params = (WindowManager.LayoutParams) row.getLayoutParams();
        parked = hide;
        if (hide) {
            row.cancelPendingInputEvents();
            row.setPressed(false);
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        params.alpha = hide ? 0f : 1f;
        row.setImportantForAccessibility(hide ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        for (int i = 0; i < row.getChildCount(); i++) {
            View key = row.getChildAt(i);
            key.setEnabled(!hide);
            if (hide) {
                key.setPressed(false);
                key.jumpDrawablesToCurrentState();
            }
        }
        try {
            // Alpha and input flags go to WindowManager in the same update.
            windows.updateViewLayout(row, params);
        } catch (IllegalArgumentException | WindowManager.BadTokenException
                 | WindowManager.InvalidDisplayException | SecurityException ex) {
            retryWindow("Android odpojil navigační lištu.");
        }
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
        if (!interactive()) {
            suspendBar();
            // SCREEN_ON and display callbacks can arrive in either order.
            if (power.isInteractive() && pendingChecks++ < 5) scheduleRefresh(16);
            return;
        }
        if (!unlocked()) {
            retryWhenReady(true);
            return;
        }
        int height = measuredHeight;
        int mandatory = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsets insets = windows.getCurrentWindowMetrics().getWindowInsets();
            mandatory = insets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.mandatorySystemGestures()).bottom;
            int type = WindowInsets.Type.navigationBars();
            int stable = insets.getInsetsIgnoringVisibility(type).bottom;
            // Some devices provide no navbar insets to windows above SystemUI.
            // There the only allowed fallback is the size seen by the setup activity.
            if (stable > 0) height = insets.getInsets(type).bottom;
        }
        if (!validHeight(height)) {
            if (height == 0) retryWhenReady(false);
            else removeBar();
            return;
        }
        pendingChecks = 0;
        int density = getResources().getDisplayMetrics().densityDpi;
        // Android's standard gesture strip is 24 dp vs 48 dp for buttons.
        // The gesture row has three separate small touch regions.
        float scale = getResources().getDisplayMetrics().density;
        boolean gesture = height < 32 * scale;
        int gap = 0;
        if (gesture && Build.VERSION.SDK_INT >= 33) {
            // Keep the entire default target outside the launcher's swipe region.
            // A smaller inset is sometimes reported while the IME is open.
            int safe = Math.max(Math.round(50 * scale), Math.min(mandatory, Math.round(64 * scale)));
            gap = Math.max(Math.round(16 * scale), safe + Math.round(liftDp * scale));
            height = Math.round(20 * scale);
        }
        if (bar != null && bar.isAttachedToWindow() && bar.getLayoutParams().height == height
                && barDensity == density && bar.gestures() == gesture && bar.bottomGap() == gap) {
            setParked(false);
            if (bar != null && gesture) resizeGestureRow();
            else paintBar();
            return;
        }
        removeBar();
        NavRow row = new NavRow(this, false, gesture, gap);
        for (int i = 0; i < ACTIONS.length; i++) {
            NavKey key = new NavKey(this, i, false, gesture);
            final int action = ACTIONS[i];
            key.setOnClickListener(v -> onKeyClick(row, action));
            if (action == GLOBAL_ACTION_HOME) {
                key.setOnLongClickListener(v -> {
                    if (canUse(row)) stopPanel("Lišta je vypnutá.");
                    return true;
                });
            }
            row.addView(key, new LinearLayout.LayoutParams(0, -1, 1f));
        }

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                row.windowWidth(screenWidth()), height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.setTitle("T Phone Navigation");
        params.windowAnimations = 0;
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        params.y = row.bottomGap();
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
            barDensity = density;
            paintBar();
            syncEvents();
            row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {}
                @Override public void onViewDetachedFromWindow(View v) {
                    if (bar != row) return;
                    bar = null;
                    parked = false;
                    retryWindow("Android odpojil navigační lištu.");
                }
            });
            row.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> row.post(() -> {
                if (bar != row || Build.VERSION.SDK_INT < 30 || row.getHeight() == 0) return;
                int[] pos = new int[2];
                row.getLocationOnScreen(pos);
                int bottom = windows.getCurrentWindowMetrics().getBounds().bottom;
                if (Math.abs(pos[1] + row.getHeight() + row.bottomGap() - bottom) > 2) {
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
        parked = false;
        syncEvents();
        if (old != null) {
            try {
                windows.removeView(old);
            } catch (IllegalArgumentException alreadyRemoved) {
                // WindowManager already dropped this view with its display.
            }
        }
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        stateChanged();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !colors || bar == null || bar.gestures() || parked || !unlocked()) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || "com.android.systemui".contentEquals(pkg)) return;
        if (MainActivity.hasSetupFocus()) {
            inSetup();
            return;
        }
        if (getPackageName().contentEquals(pkg)) {
            if (MainActivity.class.getName().equals(String.valueOf(event.getClassName()))) inSetup();
            return;
        }
        if ("com.android.launcher3".contentEquals(pkg)
                || "com.google.android.apps.nexuslauncher".contentEquals(pkg)) {
            Skin next = launcherScene(event);
            // Quickstep also announces its reset to Home *behind* an app
            // just selected from Overview. Never defer a navigation action.
            if (next == Skin.HOME && appEnteredAt != 0
                    && event.getEventTime() - appEnteredAt < 500) return;
            scene = next;
            appEnteredAt = 0;
        } else {
            appEnteredAt = event.getEventTime();
            scene = null;
        }
        paintBar();
    }

    // Only Quickstep's short state label is needed to tell two views of the
    // same activity apart. No window trees, screenshots or history.
    private Skin launcherScene(AccessibilityEvent event) {
        String cls = String.valueOf(event.getClassName()).toLowerCase(Locale.ROOT);
        if (cls.contains("recents") || cls.contains("overview")) return null;
        if (cls.contains("allapps")) return Skin.DRAWER;
        for (CharSequence label : event.getText()) {
            if (label == null || label.length() > 160) continue;
            String s = label.toString().toLowerCase(Locale.ROOT);
            if (s.contains("overview") || s.contains("recent apps") || s.contains("přehled")
                    || s.contains("nedávn")) return null;
            if (s.contains("aplikac") || s.contains("apps") || s.contains("app drawer")
                    || s.contains("app list") || s.contains("zásuvka")) return Skin.DRAWER;
        }
        return Skin.HOME;
    }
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
