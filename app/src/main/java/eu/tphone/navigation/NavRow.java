package eu.tphone.navigation;

import android.content.Context;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.LinearLayout;

/** The preview, its labels and the real touch targets use one spacing model. */
final class NavRow extends LinearLayout {
    static final int RANGE = 32;
    static final String SETTING = "spacingDeltaDp";
    private final boolean preview;
    private final float density;
    // Measured system icon centers at 185 / 359 / 534 on a 720 px Android 15 display.
    private static final float DEFAULT_STEP = (534f - 185f) / (2 * 720f);
    private int deltaDp;

    NavRow(Context context, boolean preview) {
        super(context);
        this.preview = preview;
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
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screen = preview ? Math.max(width, Math.min(dm.widthPixels, dm.heightPixels)) : width;
        if (width > 0) {
            // Keep Home centered and move the two outer hit targets symmetrically.
            float distance = screen * DEFAULT_STEP + density * deltaDp;
            float target = Math.min(screen / 3f, Math.max(48 * density, distance));
            float gap = target * width / screen;
            if (preview) gap = Math.max(gap, 56 * density);
            int pad = Math.max(0, Math.round((width - 3 * gap) / 2f));
            // The background still covers the full system bar, including its edges.
            if (pad != getPaddingLeft()) setPadding(pad, 0, pad, 0);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
