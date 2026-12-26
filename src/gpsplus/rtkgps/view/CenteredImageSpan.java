package gpsplus.rtkgps.view;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.style.ImageSpan;

/** Icon in the middle of the line, ImageSpan can do it only since Android 10 */
public class CenteredImageSpan extends ImageSpan {

    public CenteredImageSpan(Drawable drawable) {
        super(drawable);
    }

    @Override
    public int getSize(
            Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        // The height of the line stays the same as without an icon
        return getDrawable().getBounds().right;
    }

    @Override
    public void draw(
            Canvas canvas,
            CharSequence text,
            int start,
            int end,
            float x,
            int top,
            int y,
            int bottom,
            Paint paint) {
        final Drawable drawable = getDrawable();
        final Paint.FontMetricsInt fm = paint.getFontMetricsInt();
        final float middle = y + (fm.ascent + fm.descent) / 2.0f;
        canvas.save();
        canvas.translate(x, middle - drawable.getBounds().height() / 2.0f);
        drawable.draw(canvas);
        canvas.restore();
    }
}
