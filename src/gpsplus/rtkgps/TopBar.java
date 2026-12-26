package gpsplus.rtkgps;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import gpsplus.rtkgps.view.SolutionView;
import gpsplus.rtklib.RtkControlResult;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerStreamStatus;
import gpsplus.rtklib.constants.SolutionStatus;

import java.util.Locale;

/** Contents of the action bar: screen title, solution status and streams */
class TopBar {

    private static final int UPDATE_PERIOD_MS = 500;

    /** A connected stream without new observations for this long has a problem */
    private static final int DATA_TIMEOUT_MS = 15000;

    private static final int COLOR_OK = Color.rgb(0x00, 0xc8, 0x53);
    private static final int COLOR_WAIT = Color.rgb(0xff, 0x98, 0x00);
    private static final int COLOR_ERROR = Color.rgb(0xf4, 0x43, 0x36);
    private static final int COLOR_OFF = Color.rgb(0x75, 0x75, 0x75);

    interface ServiceProvider {
        /** @return null if the service is not bound */
        RtkNaviService getRtkService();
    }

    /** Remembers when the last new observations arrived */
    private static class DataWatch {
        private final RtkServerObservationStatus mObservations = new RtkServerObservationStatus();
        private long mLastTime;
        private long mLastChange = -DATA_TIMEOUT_MS;

        boolean isReceiving() {
            final long now = SystemClock.elapsedRealtime();
            if (mObservations.getNumSatellites() == 0) return false;
            final long time = mObservations.getTime().getGpsTimeMillis();
            if (time != mLastTime) {
                mLastTime = time;
                mLastChange = now;
            }
            return now - mLastChange < DATA_TIMEOUT_MS;
        }
    }

    private final Activity mActivity;
    private final ServiceProvider mServiceProvider;
    private final TextView mTitleView, mStatusView;
    private final GradientDrawable mRoverDot, mBaseDot;
    private final ColorDrawable mLine;

    private final RtkServerStreamStatus mStreams = new RtkServerStreamStatus();
    private final RtkControlResult mResult = new RtkControlResult();
    private final DataWatch mRover = new DataWatch(), mBase = new DataWatch();
    private boolean mRoverReceiving, mBaseReceiving;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mUpdate = new Runnable() {
        @Override
        public void run() {
            update();
            mHandler.postDelayed(this, UPDATE_PERIOD_MS);
        }
    };

    TopBar(Activity activity, ServiceProvider serviceProvider, View.OnClickListener onMenuClick) {
        mActivity = activity;
        mServiceProvider = serviceProvider;

        final ActionBar bar = activity.getActionBar();
        final View view = activity.getLayoutInflater().inflate(R.layout.top_bar, null);
        bar.setDisplayOptions(ActionBar.DISPLAY_SHOW_CUSTOM);
        bar.setCustomView(view, new ActionBar.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LayerDrawable background = (LayerDrawable)activity.getDrawable(
                R.drawable.action_bar_background).mutate();
        mLine = (ColorDrawable)background.findDrawableByLayerId(R.id.action_bar_line).mutate();
        bar.setBackgroundDrawable(background);

        mTitleView = view.findViewById(R.id.top_bar_title);
        mStatusView = view.findViewById(R.id.top_bar_status);
        mRoverDot = getDot(view, R.id.top_bar_rover);
        mBaseDot = getDot(view, R.id.top_bar_base);
        view.findViewById(R.id.top_bar_menu).setOnClickListener(onMenuClick);
        view.findViewById(R.id.top_bar_streams).setOnClickListener(v -> showStreams());
    }

    private static GradientDrawable getDot(View view, int id) {
        return (GradientDrawable)((TextView)view.findViewById(id))
                .getCompoundDrawables()[0].mutate();
    }

    void setTitle(int resId) {
        mTitleView.setText(resId);
    }

    void start() {
        mHandler.removeCallbacks(mUpdate);
        mUpdate.run();
    }

    void stop() {
        mHandler.removeCallbacks(mUpdate);
    }

    private void update() {
        final RtkNaviService service = mServiceProvider.getRtkService();
        final boolean started = service != null && service.isServiceStarted();

        if (started) {
            service.getStreamStatus(mStreams);
            service.getRtkStatus(mResult);
            service.getRoverObservationStatus(mRover.mObservations);
            service.getBaseObservationStatus(mBase.mObservations);
            mRoverReceiving = mRover.isReceiving();
            mBaseReceiving = mBase.isReceiving();
        }else {
            mStreams.clear();
            mRoverReceiving = mBaseReceiving = false;
        }

        mRoverDot.setColor(getStateColor(mStreams.getInputRoverStatus(), mRoverReceiving));
        mBaseDot.setColor(getStateColor(mStreams.getInputBaseStatus(), mBaseReceiving));
        updateStatus(started);
    }

    private void updateStatus(boolean started) {
        SolutionStatus status = SolutionStatus.NONE;
        String text;

        if (!started) {
            text = getUpperCase(R.string.solution_view_server_off);
        }else if (MainActivity.getDemoModeLocation().isInDemoMode()) {
            status = SolutionStatus.INTERNAL;
            text = getUpperCase(status.getNameResId());
        }else {
            status = mResult.getSolution().getSolutionStatus();
            text = getUpperCase(status.getNameResId());
            if (status != SolutionStatus.NONE) {
                text += " \u00b7 " + formatAccuracy(SolutionView.computeHRMS(mResult.getSolution()));
            }
        }

        final int color = SolutionView.getStatusColor(status);
        mStatusView.setText(text);
        mStatusView.setTextColor(status == SolutionStatus.NONE ? Color.LTGRAY : lighten(color));
        mLine.setColor(color);
    }

    private String getUpperCase(int resId) {
        return mActivity.getString(resId).toUpperCase(Locale.getDefault());
    }

    static String formatAccuracy(double meters) {
        return meters < 1 ? String.format(Locale.US, "%.1f cm", meters * 100)
                : String.format(Locale.US, "%.1f m", meters);
    }

    /** Dark status colors are not readable as text on the dark bar */
    private static int lighten(int color) {
        final int luma = (299*Color.red(color) + 587*Color.green(color)
                + 114*Color.blue(color)) / 1000;
        if (luma > 110) return color;
        return Color.rgb((Color.red(color) + 255) / 2, (Color.green(color) + 255) / 2,
                (Color.blue(color) + 255) / 2);
    }

    private static int getStateColor(int state, boolean receiving) {
        if (state == RtkServerStreamStatus.STATE_ERROR) return COLOR_ERROR;
        if (state == RtkServerStreamStatus.STATE_CLOSE) return COLOR_OFF;
        return receiving && state >= RtkServerStreamStatus.STATE_CONNECT ? COLOR_OK : COLOR_WAIT;
    }

    private void showStreams() {
        final StringBuilder sb = new StringBuilder();
        appendStream(sb, R.string.top_bar_rover, getInputText(mStreams.getInputRoverStatus(), mRoverReceiving));
        appendStream(sb, R.string.top_bar_base, getInputText(mStreams.getInputBaseStatus(), mBaseReceiving));
        appendStream(sb, R.string.top_bar_correction, getStateText(mStreams.getInputCorrectionStatus()));
        appendStream(sb, R.string.top_bar_solution1, getStateText(mStreams.getOutputSolution1Status()));
        appendStream(sb, R.string.top_bar_solution2, getStateText(mStreams.getOutputSolution2Status()));
        appendStream(sb, R.string.top_bar_log_rover, getStateText(mStreams.getLogRoverStatus()));
        appendStream(sb, R.string.top_bar_log_base, getStateText(mStreams.getLogBaseStatus()));
        appendStream(sb, R.string.top_bar_log_correction, getStateText(mStreams.getLogCorrectionStatus()));
        if (mStreams.mMsg != null && !mStreams.mMsg.trim().isEmpty()) {
            sb.append('\n').append(mStreams.mMsg.trim());
        }
        new AlertDialog.Builder(mActivity)
            .setTitle(R.string.top_bar_streams_title)
            .setMessage(sb.toString().trim())
            .setPositiveButton(android.R.string.ok, null)
            .show();
    }

    private void appendStream(StringBuilder sb, int nameId, int stateId) {
        sb.append(mActivity.getString(nameId)).append(": ")
            .append(mActivity.getString(stateId)).append('\n');
    }

    private static int getInputText(int state, boolean receiving) {
        if (state < RtkServerStreamStatus.STATE_CONNECT) return getStateText(state);
        return receiving ? R.string.stream_state_receiving : R.string.stream_state_no_data;
    }

    private static int getStateText(int state) {
        switch (state) {
        case RtkServerStreamStatus.STATE_ERROR: return R.string.stream_state_error;
        case RtkServerStreamStatus.STATE_CLOSE: return R.string.stream_state_off;
        case RtkServerStreamStatus.STATE_WAIT: return R.string.stream_state_connecting;
        default: return R.string.stream_state_connected;
        }
    }
}
