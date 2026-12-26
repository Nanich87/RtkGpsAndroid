package gpsplus.rtkgps.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import java.util.EnumMap;
import java.util.Map;

/** Draws the flag of the constellation of a satellite */
class FlagPainter {

    /** Height to width */
    private static final float ASPECT = 2.0f / 3.0f;

    private final Map<SatelliteFilter, Drawable> mFlags =
            new EnumMap<SatelliteFilter, Drawable>(SatelliteFilter.class);
    private final Path mClipPath = new Path();
    private final Paint mBorderPaint;
    private final int mWidth, mHeight;

    /** @param widthDp size of the flags of {@link #draw} */
    FlagPainter(Context context, float widthDp) {
        final float density = context.getResources().getDisplayMetrics().density;
        mWidth = Math.round(widthDp * density);
        mHeight = Math.round(widthDp * density * ASPECT);

        for (SatelliteFilter system : SatelliteFilter.values()) {
            // mutate(): the views draw the same flags in different sizes
            if (system.getFlagId() != 0)
                mFlags.put(system, context.getDrawable(system.getFlagId()).mutate());
        }

        mBorderPaint = new Paint();
        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setColor(Color.BLACK);
        mBorderPaint.setStrokeWidth(density / 2.0f);
    }

    int getHeight() {
        return mHeight;
    }

    /** Draws nothing if the system of the satellite has no flag */
    void draw(Canvas canvas, String satId, float centerX, float top) {
        final Drawable flag = mFlags.get(SatelliteFilter.valueOfSatellite(satId));
        if (flag == null) return;
        final int left = Math.round(centerX - mWidth / 2.0f);
        final int y = Math.round(top);
        flag.setBounds(left, y, left + mWidth, y + mHeight);
        flag.draw(canvas);
        canvas.drawRect(left, y, left + mWidth, y + mHeight, mBorderPaint);
    }

    /**
     * Fills a circle with the flag.
     * @return false if the system of the satellite has no flag, nothing is drawn then
     */
    boolean drawCircle(Canvas canvas, String satId, float x, float y, float radius) {
        final SatelliteFilter system = SatelliteFilter.valueOfSatellite(satId);
        final Drawable flag = mFlags.get(system);
        if (flag == null) return false;

        final int height = (int) Math.ceil(2 * radius);
        final int width = Math.round(height / ASPECT);
        final int hidden = Math.round((width - height) * getCropLeft(system));

        mClipPath.rewind();
        mClipPath.addCircle(x, y, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(mClipPath);
        canvas.translate(x - radius - hidden, y - radius);
        flag.setBounds(0, 0, width, height);
        flag.draw(canvas);
        canvas.restore();
        return true;
    }

    /** Part of the hidden width that is cut off on the left, to keep the stars visible */
    private static float getCropLeft(SatelliteFilter system) {
        switch (system) {
            case GPS:
                return 0.3f;
            case BEIDOU:
                return 0.0f;
            default:
                return 0.5f;
        }
    }
}
