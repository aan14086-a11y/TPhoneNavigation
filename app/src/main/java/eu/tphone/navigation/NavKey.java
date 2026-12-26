package eu.tphone.navigation;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.MotionEvent;
import android.view.HapticFeedbackConstants;
import android.widget.Button;

/** A single responsive hit target. No reliance on device fonts for navigation symbols. */
final class NavKey extends View {
    static final String HAPTICS = "keyHaptics";
    private static final String[] LABELS = {"Přehled aplikací", "Domů", "Zpět"};
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final int index;
    static final String OUTLINE = "keyOutline";
    private final boolean gesture;
    private boolean hasOutline;

    NavKey(Context context, int index, boolean preview) {
        this(context, index, preview, false);
    }

    NavKey(Context context, int index, boolean preview, boolean gesture) {
        super(context);
        this.index = index;
        this.gesture = gesture;
        hasOutline = gesture && context.getSharedPreferences("navigation", Context.MODE_PRIVATE)
                .getBoolean(OUTLINE, true);
        outline.setColor(0xE6263039);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeJoin(Paint.Join.ROUND);
        outline.setStrokeWidth(2.4f * getResources().getDisplayMetrics().density);
        ink.setColor(preview && index == 2 ? 0xFF66E3CD : 0xFFF7FAFC);
        if (preview) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        } else {
            setHapticFeedbackEnabled(context.getSharedPreferences("navigation", Context.MODE_PRIVATE)
                    .getBoolean(HAPTICS, true));
            setContentDescription(LABELS[index]);
            setFocusable(true);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), null, null));
        }
    }

    void setOutline(boolean enabled) {
        hasOutline = enabled;
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        // Use the system's key-down effect only. Keep normal click and long-press dispatch.
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && isClickable()
                && isEnabled() && isHapticFeedbackEnabled()) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        return super.onTouchEvent(event);
    }

    @Override public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float x = getWidth() / 2f, y = getHeight() / 2f;
        float r = Math.min(7.5f * density, Math.min(x,y) * .55f);
        if (gesture) {
            r = Math.min(7f * density, y * .69f);
            if (hasOutline) symbol(canvas, x, y, r, outline);
        }
        symbol(canvas, x, y, r, ink);
    }

    private void symbol(Canvas canvas, float x, float y, float r, Paint ink) {
        if (index == 0) {
            canvas.drawRoundRect(x-r, y-r, x+r, y+r, r*.24f, r*.24f, ink);
        } else if (index == 1) {
            canvas.drawCircle(x,y,r*1.12f,ink);
        } else {
            arrow.rewind();
            arrow.moveTo(x-r, y);
            arrow.lineTo(x+r, y-r*1.12f);
            arrow.lineTo(x+r, y+r*1.12f);
            arrow.close();
            canvas.drawPath(arrow,ink);
        }
    }
}
