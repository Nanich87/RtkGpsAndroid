package gpsplus.rtkgps.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Map scale: a bar with a round length, from millimeters to kilometers */
public class ScaleBarView extends View {

    private static final float TEXT_SIZE = 13.0f;

    private final float mDensity;
    private final Paint mLinePaint, mTextPaint, mOutlinePaint;
    private double mMetersPerPixel;

    public ScaleBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDensity = getResources().getDisplayMetrics().density;

        mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTextPaint.setColor(Color.BLACK);
        mTextPaint.setTextSize(TEXT_SIZE * mDensity);
        mTextPaint.setTextAlign(Paint.Align.CENTER);

        mOutlinePaint = new Paint(mTextPaint);
        mOutlinePaint.setColor(Color.WHITE);
        mOutlinePaint.setStyle(Paint.Style.STROKE);
        mOutlinePaint.setStrokeWidth(4 * mDensity);

        mLinePaint = new Paint();
        mLinePaint.setStrokeWidth(2 * mDensity);
    }

    public void setMetersPerPixel(double metersPerPixel) {
        if (metersPerPixel == mMetersPerPixel) return;
        mMetersPerPixel = metersPerPixel;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize((int) (130 * mDensity), widthMeasureSpec),
                resolveSize((int) (26 * mDensity), heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!(mMetersPerPixel > 0)) return;

        final float maxLength = getWidth() - 4 * mDensity;
        final double length = roundLength(maxLength * mMetersPerPixel);
        final float half = (float) (length / mMetersPerPixel / 2);
        final float center = getWidth() / 2f;
        final float bottom = getHeight() - 3 * mDensity;
        final float tick = 5 * mDensity;

        final String text = format(length);
        final float textY = bottom - tick - 2 * mDensity;
        canvas.drawText(text, center, textY, mOutlinePaint);
        canvas.drawText(text, center, textY, mTextPaint);

        drawBar(canvas, center - half, center + half, bottom, tick, Color.WHITE, 2 * mDensity);
        drawBar(canvas, center - half, center + half, bottom, tick, Color.BLACK, 0);
    }

    private void drawBar(
            Canvas canvas, float left, float right, float y, float tick, int color, float outline) {
        mLinePaint.setColor(color);
        mLinePaint.setStrokeWidth(2 * mDensity + outline);
        canvas.drawLine(left, y, right, y, mLinePaint);
        canvas.drawLine(left, y - tick, left, y, mLinePaint);
        canvas.drawLine(right, y - tick, right, y, mLinePaint);
    }

    /** The longest of 1, 2 or 5 times a power of ten that is not above max */
    static double roundLength(double max) {
        final double power = Math.pow(10, Math.floor(Math.log10(max)));
        final double k = max / power;
        return (k >= 5 ? 5 : k >= 2 ? 2 : 1) * power;
    }

    static String format(double meters) {
        if (meters >= 999) return Math.round(meters / 1000) + " km";
        if (meters >= 0.99) return Math.round(meters) + " m";
        if (meters >= 0.0099) return Math.round(meters * 100) + " cm";
        return Math.round(meters * 1000) + " mm";
    }
}
