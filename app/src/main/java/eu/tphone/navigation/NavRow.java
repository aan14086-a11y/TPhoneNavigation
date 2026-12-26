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
    static final String LIFT = "gestureLift";
    private final int gapFromBottom;
    private final float density;
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    // Both T Phone launcher states use 1/4, 1/2, 3/4 of the display width.
    private static final float DEFAULT_STEP = .25f;
    private Skin skin;
    enum Skin {
        SETUP(0xFF10181F, 0xFFF7FAFC, false),
        LIGHT(0xFFF1E6E5, 0xFF656163, false),
        DARK(0xFF202A34, 0xFFF7FAFC, false),
        HOME(0xFFF05123, 0xFFF7FAFC, true),
        DRAWER(0xFFF1E6E5, 0xFF656163, true);

        final int bg, fg;
        final boolean nativeCenter;
        Skin(int bg, int fg, boolean nativeCenter) {
            this.bg = bg;
            this.fg = fg;
            this.nativeCenter = nativeCenter;
        }
    }
    private int deltaDp;

    NavRow(Context context, boolean preview) {
        this(context, preview, false, 0);
    }

    NavRow(Context context, boolean preview, boolean gesture, int offset) {
        super(context);
        this.preview = preview;
        this.gesture = gesture;
        this.gapFromBottom = offset;
        setWillNotDraw(preview || gesture);
        density = context.getResources().getDisplayMetrics().density;
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setOrientation(HORIZONTAL);
        deltaDp = context.getSharedPreferences("navigation", Context.MODE_PRIVATE)
                .getInt(SETTING, 0);
    }

    void setSkin(Skin next) {
        if (preview || gesture || skin == next) return;
        skin = next;
        mask.setColor(next.bg);
        for (int i = 0; i < getChildCount(); ++i) {
            ((NavKey) getChildAt(i)).setAppearance(next.fg, next.nativeCenter);
        }
        invalidate();
    }

    void setDelta(int value) {
        if (value == deltaDp) return;
        deltaDp = Math.max(-RANGE, Math.min(RANGE, value));
        requestLayout();
        invalidate();
    }

    boolean gestures() { return gesture; }

    int bottomGap() { return gapFromBottom; }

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
        if (skin == null) return;
        if (!skin.nativeCenter) {
            canvas.drawColor(skin.bg);
            return;
        }
        // Keep Quickstep's actual background, scrim and center icon. Only the
        // stock Back and Recents shapes need covering, even with custom spacing.
        float y = getHeight() / 2f;
        float radius = Math.min(12f * density, y * .50f);
        for (int i = 1; i <= 3; i += 2) {
            float x = i * getWidth() * DEFAULT_STEP;
            canvas.drawRoundRect(x - radius, y - radius, x + radius, y + radius,
                    radius * .3f, radius * .3f, mask);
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
