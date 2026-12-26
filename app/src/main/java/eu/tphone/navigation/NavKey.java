package eu.tphone.navigation;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.Button;

/** A single responsive hit target. No reliance on device fonts for navigation symbols. */
final class NavKey extends View {
    private static final String[] LABELS = {"Přehled aplikací", "Domů", "Zpět"};
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final int index;

    NavKey(Context context, int index, boolean preview) {
        super(context);
        this.index = index;
        ink.setColor(preview && index == 2 ? 0xFF66E3CD : 0xFFF7FAFC);
        if (preview) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        } else {
            setContentDescription(LABELS[index]);
            setFocusable(true);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), null, null));
        }
    }

    @Override public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float x = getWidth() / 2f, y = getHeight() / 2f;
        float r = Math.min(7.5f * getResources().getDisplayMetrics().density, Math.min(x,y) * .55f);
        if (index == 0) {
            canvas.drawRoundRect(x-r, y-r, x+r, y+r, r*.24f, r*.24f, ink);
        } else if (index == 1) {
            canvas.drawCircle(x,y,r*1.07f,ink);
        } else {
            arrow.rewind();
            arrow.moveTo(x-r*1.12f, y);
            arrow.lineTo(x+r*.75f, y-r*1.12f);
            arrow.lineTo(x+r*.75f, y+r*1.12f);
            arrow.close();
            canvas.drawPath(arrow,ink);
        }
    }
}
