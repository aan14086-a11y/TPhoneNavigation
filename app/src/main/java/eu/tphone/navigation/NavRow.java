package eu.tphone.navigation;

import android.content.Context;
import android.content.res.Resources;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.LinearLayout;

/** The preview, its labels and the real touch targets use one spacing model. */
final class NavRow extends LinearLayout {
    static final int RANGE = 32;
    static final String SETTING = "spacingDeltaDp";
    private final boolean preview;
    private final float density;
    private final int sideInset;
    private int deltaDp;

    NavRow(Context context, boolean preview) {
        super(context);
        this.preview = preview;
        Resources res = context.getResources();
        density = res.getDisplayMetrics().density;
        sideInset = readInset(res);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setOrientation(HORIZONTAL);
        deltaDp = context.getSharedPreferences("navigation", Context.MODE_PRIVATE)
                .getInt(SETTING, 0);
    }

    private static int readInset(Resources res) {
        // Device overlays may customize this dimension or omit it altogether.
        try {
            int id = res.getIdentifier("rounded_corner_content_padding", "dimen", "android");
            if (id != 0) return res.getDimensionPixelSize(id);
        } catch (Resources.NotFoundException ignored) {
            // Use the proportional fallback measured on the Android 15 emulator.
        }
        return -1;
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
            // 1/4, 1/2, 3/4 of the usable width. Home never moves.
            float inset = sideInset >= 0 && sideInset < screen * .08f
                    ? sideInset : screen * .015f;
            float distance = (screen - 2 * inset) / 4f + density * deltaDp;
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
