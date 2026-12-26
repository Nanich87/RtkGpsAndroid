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
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import gpsplus.rtkgps.view.SolutionView;
import gpsplus.rtklib.RtkControlResult;
import gpsplus.rtklib.RtkServerStreamStatus;
import gpsplus.rtklib.constants.SolutionStatus;
import java.util.Locale;

/** Contents of the action bar: screen title, solution status and streams */
class TopBar {

    private static final int UPDATE_PERIOD_MS = 500;

    interface ServiceProvider {
        /** @return null if the service is not bound */
        RtkNaviService getRtkService();
    }

    private final Activity mActivity;
    private final ServiceProvider mServiceProvider;
    private final TextView mTitleView, mStatusView;
    private final GradientDrawable mRoverDot, mBaseDot;
    private final ColorDrawable mLine;

    private final StreamMonitor mMonitor = new StreamMonitor();
    private final RtkControlResult mResult = new RtkControlResult();

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mUpdate =
            new Runnable() {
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
        bar.setCustomView(
                view,
                new ActionBar.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LayerDrawable background =
                (LayerDrawable) activity.getDrawable(R.drawable.action_bar_background).mutate();
        mLine = (ColorDrawable) background.findDrawableByLayerId(R.id.action_bar_line).mutate();
        bar.setBackgroundDrawable(background);

        mTitleView = view.findViewById(R.id.top_bar_title);
        mStatusView = view.findViewById(R.id.top_bar_status);
        mRoverDot = getDot(view, R.id.top_bar_rover);
        mBaseDot = getDot(view, R.id.top_bar_base);
        view.findViewById(R.id.top_bar_menu).setOnClickListener(onMenuClick);
        view.findViewById(R.id.top_bar_streams).setOnClickListener(v -> showStreams());
    }

    private static GradientDrawable getDot(View view, int id) {
        return (GradientDrawable)
                ((TextView) view.findViewById(id)).getCompoundDrawables()[0].mutate();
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

        mMonitor.update(service);
        if (started) service.getRtkStatus(mResult);

        mRoverDot.setColor(mMonitor.getColor(StreamMonitor.ROVER));
        mBaseDot.setColor(mMonitor.getColor(StreamMonitor.BASE));
        updateStatus(started);
    }

    private void updateStatus(boolean started) {
        SolutionStatus status = SolutionStatus.NONE;
        String text;

        if (!started) {
            text = getUpperCase(R.string.solution_view_server_off);
        } else if (MainActivity.getDemoModeLocation().isInDemoMode()) {
            status = SolutionStatus.INTERNAL;
            text = getUpperCase(status.getNameResId());
        } else {
            status = mResult.getSolution().getSolutionStatus();
            text = getUpperCase(status.getNameResId());
            if (status != SolutionStatus.NONE) {
                text +=
                        " \u00b7 "
                                + formatAccuracy(SolutionView.computeHRMS(mResult.getSolution()));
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
        return meters < 1
                ? String.format(Locale.US, "%.1f cm", meters * 100)
                : String.format(Locale.US, "%.1f m", meters);
    }

    /** Dark status colors are not readable as text on the dark bar */
    private static int lighten(int color) {
        final int luma =
                (299 * Color.red(color) + 587 * Color.green(color) + 114 * Color.blue(color))
                        / 1000;
        if (luma > 110) return color;
        return Color.rgb(
                (Color.red(color) + 255) / 2,
                (Color.green(color) + 255) / 2,
                (Color.blue(color) + 255) / 2);
    }

    private void showStreams() {
        final RtkServerStreamStatus streams = mMonitor.getStreams();
        final StringBuilder sb = new StringBuilder();
        appendStream(sb, R.string.top_bar_rover, mMonitor.getTextResId(StreamMonitor.ROVER));
        appendStream(sb, R.string.top_bar_base, mMonitor.getTextResId(StreamMonitor.BASE));
        appendStream(
                sb, R.string.top_bar_correction, mMonitor.getTextResId(StreamMonitor.CORRECTION));
        appendStream(
                sb,
                R.string.top_bar_solution1,
                StreamMonitor.getStateText(streams.getOutputSolution1Status()));
        appendStream(
                sb,
                R.string.top_bar_solution2,
                StreamMonitor.getStateText(streams.getOutputSolution2Status()));
        appendStream(
                sb,
                R.string.top_bar_log_rover,
                StreamMonitor.getStateText(streams.getLogRoverStatus()));
        appendStream(
                sb,
                R.string.top_bar_log_base,
                StreamMonitor.getStateText(streams.getLogBaseStatus()));
        appendStream(
                sb,
                R.string.top_bar_log_correction,
                StreamMonitor.getStateText(streams.getLogCorrectionStatus()));
        if (streams.mMsg != null && !streams.mMsg.trim().isEmpty()) {
            sb.append('\n').append(streams.mMsg.trim());
        }
        new AlertDialog.Builder(mActivity)
                .setTitle(R.string.top_bar_streams_title)
                .setMessage(sb.toString().trim())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void appendStream(StringBuilder sb, int nameId, int stateId) {
        sb.append(mActivity.getString(nameId))
                .append(": ")
                .append(mActivity.getString(stateId))
                .append('\n');
    }
}
