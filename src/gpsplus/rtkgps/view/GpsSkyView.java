package gpsplus.rtkgps.view;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import gpsplus.rtkgps.BuildConfig;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkCommon.Dops;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerObservationStatus.SatStatus;
import java.text.DecimalFormat;

public class GpsSkyView extends View {

    @SuppressWarnings("unused")
    private static final boolean DBG = BuildConfig.DEBUG & true;

    static final String TAG = GpsSkyView.class.getSimpleName();

    public static final String BAND_L1 = "L1";

    public static final String BAND_L2 = "L2";

    public static final String BAND_L5 = "L5";

    // Sizes in dp
    private static final float SAT_RADIUS = 14.0f;

    /** Ring with the color of the signal strength */
    private static final float SAT_RING_WIDTH = 3.0f;

    /** Drawn over the flags of satellites that are not used */
    private static final int COLOR_NOT_VALID_SHADE = Color.argb(0x70, 0, 0, 0);

    private static final int COLOR_GRID = Color.rgb(0xa0, 0xa0, 0xa0);

    private static final int COLOR_TEXT = Color.rgb(0xf0, 0xf0, 0xf0);

    static final int COLOR_NOT_VALID_SAT = Color.LTGRAY;

    private static final float SAT_PRN_TEXT_SIZE = 10.5f;

    private static final float GRID_TEXT_SIZE = 13.0f;

    private static final float FLAG_WIDTH = 18.0f;

    /** Signal strength in dBHz and its color, the colors in between are blended */
    private static final int[] SNR_LEVELS = {25, 36, 43, 50};

    private static final int[] SNR_COLORS = {
        Color.rgb(0xe5, 0x39, 0x35),
        Color.rgb(0xff, 0xa0, 0x00),
        Color.rgb(0xff, 0xeb, 0x3b),
        Color.rgb(0x00, 0xc8, 0x53)
    };

    /** The sizes above in pixels */
    private final float mSatRadius, mPrnTextSize, mGridTextSize;

    private String mBand;

    private final RtkServerObservationStatus mStatus;
    private final gpsplus.rtklib.RtkCommon.Dops mDops;

    private final DecimalFormat mDopsFormatter;

    private final Paint mGridStrokePaint;
    private final Paint mSkyTextPaint, mSkyTextBackgroundPaint;
    private final Paint mLeftInfoTextPaint;
    private final FlagPainter mFlagPainter;
    private SatelliteFilter mFilter = SatelliteFilter.ALL;

    private final Paint mSatelliteFillPaint, mSatelliteStrokePaint, mSatellitePrnPaint;
    private final Paint mSatelliteRingPaint, mSatellitePrnBackgroundPaint;

    public GpsSkyView(Context context, AttributeSet attrs) {

        super(context, attrs);

        final float density = getResources().getDisplayMetrics().density;
        mSatRadius = SAT_RADIUS * density;
        mPrnTextSize = SAT_PRN_TEXT_SIZE * density;
        mGridTextSize = GRID_TEXT_SIZE * density;

        mStatus = new RtkServerObservationStatus();
        mDops = new Dops();
        mBand = BAND_L1;

        mGridStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGridStrokePaint.setColor(COLOR_GRID);
        mGridStrokePaint.setStyle(Paint.Style.STROKE);
        mGridStrokePaint.setStrokeWidth(density);

        mSkyTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FAKE_BOLD_TEXT_FLAG);
        mSkyTextPaint.setColor(COLOR_TEXT);
        mSkyTextPaint.setTextSize(mGridTextSize);
        mSkyTextPaint.setTextAlign(Paint.Align.CENTER);

        mSkyTextBackgroundPaint = new Paint(mSkyTextPaint);
        mSkyTextBackgroundPaint.setStyle(Paint.Style.STROKE);
        mSkyTextBackgroundPaint.setColor(Color.BLACK);
        mSkyTextBackgroundPaint.setStrokeWidth(4 * density);

        mLeftInfoTextPaint = new Paint(mSkyTextPaint);
        mLeftInfoTextPaint.setTextAlign(Paint.Align.LEFT);

        mSatelliteFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSatelliteFillPaint.setStyle(Paint.Style.FILL);

        mSatelliteStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSatelliteStrokePaint.setColor(Color.BLACK);
        mSatelliteStrokePaint.setStyle(Paint.Style.STROKE);
        mSatelliteStrokePaint.setStrokeWidth(density);

        mSatellitePrnPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FAKE_BOLD_TEXT_FLAG);
        mSatellitePrnPaint.setColor(Color.WHITE);
        mSatellitePrnPaint.setTextSize(mPrnTextSize);
        mSatellitePrnPaint.setTextAlign(Paint.Align.CENTER);

        mSatellitePrnBackgroundPaint = new Paint(mSatellitePrnPaint);
        mSatellitePrnBackgroundPaint.setStyle(Paint.Style.STROKE);
        mSatellitePrnBackgroundPaint.setStrokeJoin(Paint.Join.ROUND);
        mSatellitePrnBackgroundPaint.setColor(Color.BLACK);
        mSatellitePrnBackgroundPaint.setStrokeWidth(3 * density);

        mSatelliteRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSatelliteRingPaint.setStyle(Paint.Style.STROKE);
        mSatelliteRingPaint.setStrokeWidth(SAT_RING_WIDTH * density);

        mFlagPainter = new FlagPainter(context, FLAG_WIDTH);

        mDopsFormatter = new DecimalFormat("0.0");

        setFocusable(true);
    }

    public void setStats(RtkServerObservationStatus status) {
        status.copyTo(mStatus);
        mStatus.getDops(mDops);
        invalidate();
    }

    /**
     *
     * @param band {@link BAND_L1}, {@link BAND_L2}, {@link BAND_L5}
     */
    public void setFreqBand(final String band) {
        if (!TextUtils.equals(band, BAND_L1)
                && !TextUtils.equals(band, BAND_L2)
                && !TextUtils.equals(band, BAND_L5)) throw new IllegalArgumentException();

        mBand = band;
        invalidate();
    }

    public void setSatelliteFilter(SatelliteFilter filter) {
        mFilter = filter;
        invalidate();
    }

    public String getBand() {
        return mBand;
    }

    private void drawSky(Canvas c, float s) {
        float radius = s / 2.0f;

        for (double a = 0; a < 360; a += 45) {
            int x = (int) ((radius - mSatRadius) * Math.sin(Math.toRadians(a)));
            int y = (int) ((radius - mSatRadius) * Math.cos(Math.toRadians(a)));
            c.drawLine(radius, radius, radius + x, radius + y, mGridStrokePaint);
        }

        c.drawCircle(radius, radius, elevationToRadius(s, 0.0f), mGridStrokePaint);
        c.drawCircle(radius, radius, elevationToRadius(s, 60.0f), mGridStrokePaint);
        c.drawCircle(radius, radius, elevationToRadius(s, 30.0f), mGridStrokePaint);

        final Context ctx = getContext();
        drawTextWithBackground(
                c,
                ctx.getString(R.string.sky_plot_north),
                radius,
                mSatRadius + 0.4f * mGridTextSize);
        drawTextWithBackground(
                c,
                ctx.getString(R.string.sky_plot_east),
                2.0f * radius - mSatRadius,
                radius + 0.4f * mGridTextSize);
        drawTextWithBackground(
                c,
                ctx.getString(R.string.sky_plot_south),
                radius,
                2.0f * radius - mSatRadius + 0.4f * mGridTextSize);
        drawTextWithBackground(
                c,
                ctx.getString(R.string.sky_plot_west),
                mSatRadius,
                (radius + 0.4f * mGridTextSize));
        // Elevation of the inner circles
        for (int elevation = 30; elevation <= 60; elevation += 30) {
            drawTextWithBackground(
                    c,
                    elevation + "\u00b0",
                    radius,
                    radius + elevationToRadius(s, elevation) + 0.4f * mGridTextSize);
        }
    }

    private void drawTextWithBackground(Canvas c, String str, float x, float y) {
        c.drawText(str, x, y, mSkyTextBackgroundPaint);
        c.drawText(str, x, y, mSkyTextPaint);
    }

    /** @param valid draw the satellites used in the solution, or the others */
    private void drawSatellites(Canvas canvas, float s, boolean valid) {
        final int numSatellites;
        final SatStatus satStatus;

        numSatellites = mStatus.getNumSatellites();
        satStatus = new SatStatus();

        for (int i = 0; i < numSatellites; ++i) {
            int snr;
            double radius, angle;
            float x, y;

            mStatus.getSatStatus(i, satStatus);

            if (satStatus.getElevation() <= 0.0) continue;
            if (satStatus.isValid() != valid) continue;
            if (!mFilter.accepts(satStatus)) continue;
            if (BAND_L1.equals(mBand)) {
                snr = satStatus.getFreq1Snr();
            } else if (BAND_L2.equals(mBand)) {
                snr = satStatus.getFreq2Snr();
            } else {
                snr = satStatus.getFreq3Snr();
            }

            mSatelliteRingPaint.setColor(getSatellitePaintColor(snr, satStatus.isValid()));

            radius = elevationToRadius(s, Math.toDegrees(satStatus.getElevation()));
            angle = satStatus.getAzimuth();

            x = (float) ((s / 2) + (radius * Math.sin(angle)));
            y = (float) ((s / 2) - (radius * Math.cos(angle)));

            if (!mFlagPainter.drawCircle(canvas, satStatus.getSatId(), x, y, mSatRadius)) {
                mSatelliteFillPaint.setColor(Color.DKGRAY);
                canvas.drawCircle(x, y, mSatRadius, mSatelliteFillPaint);
            }
            if (!valid) {
                mSatelliteFillPaint.setColor(COLOR_NOT_VALID_SHADE);
                canvas.drawCircle(x, y, mSatRadius, mSatelliteFillPaint);
            }
            canvas.drawCircle(
                    x,
                    y,
                    mSatRadius - mSatelliteRingPaint.getStrokeWidth() / 2.0f,
                    mSatelliteRingPaint);
            canvas.drawCircle(x, y, mSatRadius, mSatelliteStrokePaint);

            final float textY = y + 0.36f * mPrnTextSize;
            canvas.drawText(satStatus.getSatId(), x, textY, mSatellitePrnBackgroundPaint);
            canvas.drawText(satStatus.getSatId(), x, textY, mSatellitePrnPaint);
        }
    }

    private int countFilteredSatellites() {
        final SatStatus satStatus = new SatStatus();
        int count = 0;
        for (int i = 0; i < mStatus.getNumSatellites(); ++i) {
            mStatus.getSatStatus(i, satStatus);
            if (mFilter.accepts(satStatus)) ++count;
        }
        return count;
    }

    private void printInfo(Canvas canvas, float s) {
        final String numOfSat =
                String.format(
                        getContext().getString(R.string.sky_plot_num_of_sat),
                        countFilteredSatellites());

        String plotName;
        try {
            plotName =
                    getResources()
                                    .getStringArray(gpsplus.rtkgps.R.array.rtk_server_receiver)[
                                    mStatus.getReceiver()]
                            + " "
                            + mBand;
        } catch (Resources.NotFoundException e) {
            plotName = "Rover L1";
        }

        final String gdop = "GDOP: " + mDopsFormatter.format(mDops.getGdop());

        mLeftInfoTextPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(plotName, 0, mGridTextSize, mLeftInfoTextPaint);
        canvas.drawText(numOfSat, 0, s - 0.3f * mGridTextSize, mLeftInfoTextPaint);
        mLeftInfoTextPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(gdop, s, s - 0.3f * mGridTextSize, mLeftInfoTextPaint);
    }

    static int getSatellitePaintColor(int snr, boolean valid) {
        if (!valid) return COLOR_NOT_VALID_SAT;
        if (snr <= SNR_LEVELS[0]) return SNR_COLORS[0];
        for (int i = 1; i < SNR_LEVELS.length; ++i) {
            if (snr > SNR_LEVELS[i]) continue;
            final float k = (float) (snr - SNR_LEVELS[i - 1]) / (SNR_LEVELS[i] - SNR_LEVELS[i - 1]);
            final int from = SNR_COLORS[i - 1], to = SNR_COLORS[i];
            return Color.rgb(
                    Math.round(Color.red(from) + k * (Color.red(to) - Color.red(from))),
                    Math.round(Color.green(from) + k * (Color.green(to) - Color.green(from))),
                    Math.round(Color.blue(from) + k * (Color.blue(to) - Color.blue(from))));
        }
        return SNR_COLORS[SNR_COLORS.length - 1];
    }

    private float elevationToRadius(float s, double elev) {
        return ((s / 2.0f) - mSatRadius) * (90.0f - (float) elev) / 90.0f;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Keep the view squared
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);

        if (w != 0) {
            w = w - getPaddingLeft() - getPaddingRight();
        }
        if (h != 0) {
            h = h - getPaddingTop() - getPaddingBottom();
        }

        int d = w == 0 ? h : h == 0 ? w : w < h ? w : h;
        setMeasuredDimension(d, d);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w, h, s;

        super.onDraw(canvas);

        w = getWidth() - getPaddingLeft() - getPaddingRight();
        h = getHeight() - getPaddingTop() - getPaddingBottom();
        s = (w < h) ? w : h;

        drawSky(canvas, s);
        // The used ones stay on top where they overlap
        drawSatellites(canvas, s, false);
        drawSatellites(canvas, s, true);
        printInfo(canvas, s);
    }
}
