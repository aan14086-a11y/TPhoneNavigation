package eu.tphone.navigation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Region;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.LinearLayout;

/** The preview, its labels and the real touch targets use one spacing model. */
final class NavRow extends LinearLayout {
    static final int RANGE = 32;
    static final String SETTING = "spacingDeltaDp";
    private final boolean preview;
    private final boolean gesture;
    private final float density;
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    // Measured system icon centers at 185 / 359 / 534 on a 720 px Android 15 display.
    private static final float DEFAULT_STEP = (534f - 185f) / (2 * 720f);
    private int deltaDp;

    NavRow(Context context, boolean preview) {
        this(context, preview, false);
    }

    NavRow(Context context, boolean preview, boolean gesture) {
        super(context);
        this.preview = preview;
        this.gesture = gesture;
        mask.setColor(0xFF202A34);
        setWillNotDraw(preview || gesture);
        density = context.getResources().getDisplayMetrics().density;
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setOrientation(HORIZONTAL);
        deltaDp = context.getSharedPreferences("navigation", Context.MODE_PRIVATE)
                .getInt(SETTING, 0);
    }

    void setDelta(int value) {
        if (value == deltaDp) return;
        deltaDp = Math.max(-RANGE, Math.min(RANGE, value));
        requestLayout();
        invalidate();
    }

    boolean gestures() { return gesture; }

    // At 24 dp the stock handle runs through the middle of the inset.
    // Put the circles just above it at roughly the original buttons' height.
    int bottomGap() {
        return gesture && Build.VERSION.SDK_INT >= 33 ? Math.round(14 * density) : 0;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!gesture || !changed || Build.VERSION.SDK_INT < 33 || getRootSurfaceControl() == null) return;
        // The shifted top edge can overlap the content of the underlying app.
        // Only the three icons and their immediate margins consume touches there.
        Region targets = new Region();
        int half = Math.round(17 * density);
        for (int i = 0; i < getChildCount(); i++) {
            View key = getChildAt(i);
            int x = (key.getLeft() + key.getRight()) / 2;
            targets.op(x - half, 0, x + half, getHeight(), Region.Op.UNION);
        }
        getRootSurfaceControl().setTouchableRegion(targets);
    }

    private float step(int screen) {
        return Math.min(screen / 3f, Math.max(48 * density,
                screen * DEFAULT_STEP + density * deltaDp));
    }

    // In gesture mode leave the two outer margins available to the system,
    // e.g. for the IME picker and keyboard dismissal.
    int windowWidth(int screen) {
        return gesture && screen > 0 ? Math.round(3 * step(screen)) : LayoutParams.MATCH_PARENT;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (preview || gesture) return;
        // In three-button mode SystemUI still draws its own symbols underneath.
        // Hide each one locally, keeping the wallpaper between the keys visible.
        float mid = getWidth() / 2f, y = getHeight() / 2f;
        float radius = Math.min(16 * density, y);
        for (int i = 0; i < getChildCount(); ++i) {
            View child = getChildAt(i);
            float old = mid + (i - 1) * getWidth() * DEFAULT_STEP;
            float now = (child.getLeft() + child.getRight()) / 2f;
            canvas.drawRoundRect(Math.min(old, now) - radius, y - radius,
                    Math.max(old, now) + radius, y + radius, radius, radius, mask);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screen = preview ? Math.max(width, Math.min(dm.widthPixels, dm.heightPixels)) : width;
        if (width > 0 && !gesture) {
            // Keep Home centered and move the two outer hit targets symmetrically.
            float gap = step(screen) * width / screen;
            if (preview) gap = Math.max(gap, 56 * density);
            int pad = Math.max(0, Math.round((width - 3 * gap) / 2f));
            if (pad != getPaddingLeft()) setPadding(pad, 0, pad, 0);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
