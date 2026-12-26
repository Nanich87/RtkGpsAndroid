package gpsplus.rtkgps.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Style;
import android.graphics.PorterDuff.Mode;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.OverScroller;
import gpsplus.rtkgps.BuildConfig;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerObservationStatus.SatStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SnrView extends View {

    @SuppressWarnings("unused")
    private static final boolean DBG = BuildConfig.DEBUG & true;

    static final String TAG = SnrView.class.getSimpleName();

    public static final int BAND_ANY = 0;

    public static final int BAND_L1 = 1;

    public static final int BAND_L2 = 2;

    public static final int BAND_L5 = 5;

    private static final int COLOR_BAR = Color.argb(0x80, 0xff, 0xff, 0xff);

    private static final int MIN_SNR = 10;

    private static final int MAX_SNR = 60;

    private static final int GRID_TEXT_SIZE = 14;

    private static final float FLAG_WIDTH = 15.0f;

    private static final int GRID_COLOR = Color.GRAY;

    /** Lighter than the grid, so that the small text is readable on black */
    private static final int GRID_TEXT_COLOR = Color.rgb(0xf0, 0xf0, 0xf0);

    private static final SatStatus TEST_SAT_STATUS[] =
            new SatStatus[] {
                new SatStatus(10, 0, 0, 10, 10, 10, false),
                new SatStatus(15, 0, 0, 15, 15, 15, true),
                new SatStatus(20, 0, 0, 20, 20, 20, true),
                new SatStatus(25, 0, 0, 25, 25, 25, true),
                new SatStatus(30, 0, 0, 30, 30, 30, true),
                new SatStatus(35, 0, 0, 35, 35, 35, true),
                new SatStatus(40, 0, 0, 40, 40, 40, true),
                new SatStatus(45, 0, 0, 45, 45, 45, true),
            };

    private final RtkServerObservationStatus mStatus;

    private int mBand;

    private final Paint mGridPaint, mGridTextPaint, mGridTextBackground;
    private final Paint mBarPaint, mBarFillPaint;
    private final Paint mScrollThumbPaint;
    private final FlagPainter mFlagPainter;

    private SatelliteFilter mFilter = SatelliteFilter.ALL;

    /** Satellites accepted by the filter */
    private final List<SatStatus> mSatellites = new ArrayList<SatStatus>();

    private final OverScroller mScroller;
    private final GestureDetector mGestureDetector;

    /** Horizontal offset of the bars, px */
    private float mScrollOffset;

    public SnrView(Context context) {
        this(context, null);
    }

    public SnrView(Context context, AttributeSet attrs) {
        super(context, attrs);

        int gridTextSize;
        int gridTextColor;

        mStatus = new RtkServerObservationStatus();
        mBand = BAND_ANY;

        // process style attributes
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.GTimeView, 0, 0);
        try {
            gridTextSize = a.getInt(R.styleable.SnrView_grid_text_size, GRID_TEXT_SIZE);
            gridTextColor = a.getColor(R.styleable.SnrView_grid_text_color, GRID_TEXT_COLOR);
        } finally {
            a.recycle();
        }

        final float density = getResources().getDisplayMetrics().density;

        mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGridPaint.setColor(GRID_COLOR);
        mGridPaint.setStyle(Style.STROKE);

        mGridTextPaint = new Paint(mGridPaint);
        mGridTextPaint.setColor(gridTextColor);
        mGridTextPaint.setTextSize(gridTextSize * density);
        mGridTextPaint.setTextAlign(Paint.Align.CENTER);
        mGridTextPaint.setStyle(Style.FILL);

        mGridTextBackground = new Paint();
        mGridTextBackground.setColor(Color.TRANSPARENT);
        mGridTextBackground.setStyle(Style.FILL);
        mGridTextBackground.setXfermode(new PorterDuffXfermode(Mode.CLEAR));

        mBarPaint = new Paint();
        mBarPaint.setColor(COLOR_BAR);
        mBarPaint.setStyle(Style.STROKE);
        mBarPaint.setStrokeWidth(1.0f);

        mBarFillPaint = new Paint();
        mBarFillPaint.setColor(Color.TRANSPARENT);
        mBarFillPaint.setStyle(Style.FILL);

        mScrollThumbPaint = new Paint();
        mScrollThumbPaint.setColor(COLOR_BAR);
        mScrollThumbPaint.setStyle(Style.FILL);

        mFlagPainter = new FlagPainter(context, FLAG_WIDTH);

        mScroller = new OverScroller(context);
        mGestureDetector = new GestureDetector(context, mGestureListener);

        updateSatellites();
    }

    private final GestureDetector.OnGestureListener mGestureListener =
            new GestureDetector.SimpleOnGestureListener() {

                @Override
                public boolean onDown(MotionEvent e) {
                    mScroller.forceFinished(true);
                    return getMaxScroll() > 0;
                }

                @Override
                public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    mScrollOffset = clampScroll(mScrollOffset + dx);
                    postInvalidateOnAnimation();
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                    mScroller.fling(
                            (int) mScrollOffset,
                            0,
                            (int) -vx,
                            0,
                            0,
                            (int) Math.ceil(getMaxScroll()),
                            0,
                            0);
                    postInvalidateOnAnimation();
                    return true;
                }
            };

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return mGestureDetector.onTouchEvent(event) || super.onTouchEvent(event);
    }

    @Override
    public void computeScroll() {
        if (mScroller.computeScrollOffset()) {
            mScrollOffset = clampScroll(mScroller.getCurrX());
            postInvalidateOnAnimation();
        }
    }

    public void setStats(RtkServerObservationStatus status) {
        status.copyTo(mStatus);
        updateSatellites();
        invalidate();
    }

    public void setSatelliteFilter(SatelliteFilter filter) {
        if (mFilter == filter) return;
        mFilter = filter;
        mScroller.forceFinished(true);
        mScrollOffset = 0;
        updateSatellites();
        invalidate();
    }

    private void updateSatellites() {
        mSatellites.clear();
        if (isInEditMode()) {
            for (SatStatus s : TEST_SAT_STATUS) mSatellites.add(s);
            return;
        }
        for (int i = 0; i < mStatus.getNumSatellites(); ++i) {
            final SatStatus s = new SatStatus();
            mStatus.getSatStatus(i, s);
            if (mFilter.accepts(s)) mSatellites.add(s);
        }
    }

    /** Area of the bars: the grid without the dBHz labels */
    private RectF getBarsRect() {
        final RectF rect = getGridRect();
        final float density = getResources().getDisplayMetrics().density;
        rect.left += 2 * density;
        rect.right -= getSnrLabelLength() + 4 * density;
        return rect;
    }

    /** The bars fill the chart, but never get narrower than the satellite ID */
    private float getBarBoxWidth(RectF barsRect) {
        if (mSatellites.isEmpty()) return 0;
        final float minWidth =
                mGridTextPaint.measureText("G00") + 6 * getResources().getDisplayMetrics().density;
        return Math.max(minWidth, barsRect.width() / mSatellites.size());
    }

    private float getMaxScroll() {
        final RectF rect = getBarsRect();
        return Math.max(0, getBarBoxWidth(rect) * mSatellites.size() - rect.width());
    }

    private float clampScroll(float offset) {
        return Math.max(0, Math.min(offset, getMaxScroll()));
    }

    /**
     *
     * @param band {@link BAND_ANY}, {@link BAND_L1}, {@link BAND_L2}, {@link BAND_L5}
     */
    public void setFreqBand(int band) {
        switch (band) {
            case BAND_ANY:
            case BAND_L1:
            case BAND_L2:
            case BAND_L5:
                mBand = band;
                break;
            default:
                throw new IllegalArgumentException();
        }
        invalidate();
    }

    private RectF getGridRect() {
        float left, top, right, bottom;

        left = getPaddingLeft();
        top = getPaddingTop();
        right = getWidth() - getPaddingRight() - getPaddingLeft() - 2 * mGridPaint.getStrokeWidth();
        bottom =
                getHeight()
                        - getPaddingBottom()
                        - getPaddingTop()
                        - 2 * mGridPaint.getStrokeWidth();

        float headerSize = mGridTextPaint.getTextSize() + 5;
        // satellite IDs, flags and the scroll position
        float footerSize =
                headerSize
                        + mFlagPainter.getHeight()
                        + 8 * getResources().getDisplayMetrics().density;

        return new RectF(left, top + headerSize, right, bottom - footerSize);
    }

    private float getSnrLabelLength() {
        return mGridTextPaint.measureText("60") + 5;
    }

    private void drawGrid(Canvas canvas) {
        final RectF gridRect = getGridRect();
        canvas.drawRect(gridRect, mGridPaint);

        final float rectWidth = gridRect.bottom - gridRect.top;
        final float snrLabelLength = getSnrLabelLength();
        for (int snr = MIN_SNR + 10; snr < MAX_SNR; snr += 10) {
            float y = gridRect.bottom - rectWidth * (snr - MIN_SNR) / (MAX_SNR - MIN_SNR);

            canvas.drawLine(gridRect.left, y, gridRect.right - snrLabelLength, y, mGridPaint);

            canvas.drawText(
                    String.valueOf(snr),
                    gridRect.right - snrLabelLength / 2,
                    y + mGridTextPaint.getTextSize() * 0.4f,
                    mGridTextPaint);
        }
    }

    private void drawSnr(Canvas canvas) {
        final RectF gridRect;
        final float density;
        float interBarWidth;
        final int numSatellites;
        SatStatus satStatus;

        numSatellites = mSatellites.size();

        if (numSatellites == 0) return;

        gridRect = getBarsRect();
        density = getResources().getDisplayMetrics().density;
        interBarWidth = 4 * density;

        if (gridRect.left < 0
                || gridRect.right < 0
                || gridRect.right <= gridRect.left
                || ((gridRect.right - gridRect.left) < 2 * interBarWidth)) {
            Log.v(TAG, "Canvas too small");
            return;
        }

        final float barBoxWidth = getBarBoxWidth(gridRect);
        final float dbhzHeight = (gridRect.bottom - gridRect.top) / (MAX_SNR - MIN_SNR);
        final RectF barBox = new RectF();

        if (barBoxWidth <= interBarWidth) {
            interBarWidth = 0.0f;
        }

        // The number of satellites changes while scrolling
        mScrollOffset = clampScroll(mScrollOffset);

        canvas.save();
        canvas.clipRect(gridRect.left, 0, gridRect.right, getHeight());

        final int[] bandSnr = new int[3];
        for (int i = 0; i < numSatellites; ++i) {
            float snr;
            final float x1, x2;

            barBox.set(
                    gridRect.left + i * barBoxWidth - mScrollOffset,
                    gridRect.top,
                    gridRect.left + (i + 1) * barBoxWidth - mScrollOffset,
                    gridRect.bottom + mGridPaint.getStrokeWidth() * density);

            x1 = barBox.left + interBarWidth / 2.0f;
            x2 = barBox.right - interBarWidth / 2.0f;
            // assertTrue(x2>=x1);

            if (barBox.right < gridRect.left || barBox.left > gridRect.right) continue;

            satStatus = mSatellites.get(i);

            // Text
            canvas.drawText(
                    satStatus.getSatId(),
                    barBox.left + barBoxWidth / 2.0f,
                    gridRect.bottom + mGridTextPaint.getTextSize(),
                    mGridTextPaint);
            mFlagPainter.draw(
                    canvas,
                    satStatus.getSatId(),
                    barBox.left + barBoxWidth / 2.0f,
                    gridRect.bottom + mGridTextPaint.getTextSize() + 4 * density);

            // Fill
            if (satStatus.isValid()) {
                // The bands are drawn over each other, the strongest first,
                // with a dark line on top of each to tell them apart
                bandSnr[0] = mBand == BAND_ANY || mBand == BAND_L1 ? satStatus.getFreq1Snr() : 0;
                bandSnr[1] = mBand == BAND_ANY || mBand == BAND_L2 ? satStatus.getFreq2Snr() : 0;
                bandSnr[2] = mBand == BAND_ANY || mBand == BAND_L5 ? satStatus.getFreq3Snr() : 0;
                Arrays.sort(bandSnr);
                for (int band = bandSnr.length - 1; band >= 0; --band) {
                    if (bandSnr[band] <= MIN_SNR) break;
                    final float yTop =
                            barBox.bottom
                                    - (Math.min(bandSnr[band], MAX_SNR) - MIN_SNR) * dbhzHeight;
                    mBarFillPaint.setColor(GpsSkyView.getSatellitePaintColor(bandSnr[band], true));
                    canvas.drawRect(x1, yTop, x2, barBox.bottom, mBarFillPaint);
                    mBarFillPaint.setColor(Color.BLACK);
                    canvas.drawRect(x1, yTop, x2, yTop + density, mBarFillPaint);
                }
            }

            // Stroke
            snr =
                    Math.max(
                            satStatus.getFreq1Snr(),
                            Math.max(satStatus.getFreq2Snr(), satStatus.getFreq3Snr()));
            if (snr > MAX_SNR) snr = MAX_SNR;
            if (snr > MIN_SNR) {
                float yTop = barBox.bottom - (snr - MIN_SNR) * dbhzHeight;
                canvas.drawLine(x1, yTop, x1, barBox.bottom, mBarPaint);
                canvas.drawLine(x1, yTop, x2, yTop, mBarPaint);
                canvas.drawLine(x2, yTop, x2, barBox.bottom, mBarPaint);
            }
        }

        canvas.restore();

        final float contentWidth = barBoxWidth * numSatellites;
        if (contentWidth > gridRect.width() + 1) {
            final float scale = gridRect.width() / contentWidth;
            final float left = gridRect.left + mScrollOffset * scale;
            final float bottom = getHeight() - getPaddingBottom();
            canvas.drawRect(
                    left,
                    bottom - 2 * density,
                    left + gridRect.width() * scale,
                    bottom,
                    mScrollThumbPaint);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        drawGrid(canvas);
        drawSnr(canvas);
    }
}
