package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;
import gpsplus.rtkgps.R;
import gpsplus.rtkgps.StreamMonitor;
import gpsplus.rtklib.constants.StreamType;

/** What is needed to show a stream in the list and to open its settings */
enum Stream {
    RECEIVER(
            Group.INPUT,
            StreamMonitor.ROVER,
            InputRoverFragment.SHARED_PREFS_NAME,
            R.drawable.ic_antenna,
            R.string.input_streams_receiver,
            R.string.input_streams_receiver_info),
    BASE(
            Group.INPUT,
            StreamMonitor.BASE,
            InputBaseFragment.SHARED_PREFS_NAME,
            R.drawable.ic_tower,
            R.string.input_streams_base,
            R.string.input_streams_base_info),
    CORRECTIONS(
            Group.INPUT,
            StreamMonitor.CORRECTION,
            InputCorrectionFragment.SHARED_PREFS_NAME,
            R.drawable.ic_corrections,
            R.string.input_streams_corrections,
            R.string.input_streams_corrections_info),

    SOLUTION1(
            Group.OUTPUT,
            StreamMonitor.SOLUTION1,
            OutputSolution1Fragment.SHARED_PREFS_NAME,
            R.drawable.ic_position,
            R.string.output_streams_solution1,
            R.string.output_streams_solution1_info),
    SOLUTION2(
            Group.OUTPUT,
            StreamMonitor.SOLUTION2,
            OutputSolution2Fragment.SHARED_PREFS_NAME,
            R.drawable.ic_position,
            R.string.output_streams_solution2,
            R.string.output_streams_solution2_info),
    GPX(
            Group.OUTPUT,
            StreamMonitor.GPX,
            OutputGPXTraceFragment.SHARED_PREFS_NAME,
            R.drawable.ic_track,
            R.string.output_streams_gpx,
            R.string.output_streams_gpx_info),

    LOG_RECEIVER(
            Group.LOG,
            StreamMonitor.LOG_ROVER,
            LogRoverFragment.SHARED_PREFS_NAME,
            R.drawable.ic_antenna,
            R.string.log_streams_receiver,
            R.string.log_streams_receiver_info),
    LOG_BASE(
            Group.LOG,
            StreamMonitor.LOG_BASE,
            LogBaseFragment.SHARED_PREFS_NAME,
            R.drawable.ic_tower,
            R.string.log_streams_base,
            R.string.log_streams_base_info),
    LOG_CORRECTIONS(
            Group.LOG,
            StreamMonitor.LOG_CORRECTION,
            LogCorrectionFragment.SHARED_PREFS_NAME,
            R.drawable.ic_corrections,
            R.string.log_streams_corrections,
            R.string.log_streams_corrections_info);

    enum Group {
        INPUT(R.string.navdraw_item_input_streams),
        OUTPUT(R.string.navdraw_item_output_streams),
        LOG(R.string.navdraw_item_log_streams);

        final int titleResId;

        Group(int titleResId) {
            this.titleResId = titleResId;
        }
    }

    static final String KEY_ENABLE = "enable";

    final Group group;
    final int monitorId;
    final String prefsName;
    final int iconResId, titleResId, infoResId;

    Stream(
            Group group,
            int monitorId,
            String prefsName,
            int iconResId,
            int titleResId,
            int infoResId) {
        this.group = group;
        this.monitorId = monitorId;
        this.prefsName = prefsName;
        this.iconResId = iconResId;
        this.titleResId = titleResId;
        this.infoResId = infoResId;
    }

    StreamFragment createFragment() {
        switch (this) {
            case RECEIVER:
                return new InputRoverFragment();
            case BASE:
                return new InputBaseFragment();
            case CORRECTIONS:
                return new InputCorrectionFragment();
            case SOLUTION1:
                return new OutputSolution1Fragment();
            case SOLUTION2:
                return new OutputSolution2Fragment();
            case GPX:
                return new OutputGPXTraceFragment();
            case LOG_RECEIVER:
                return new LogRoverFragment();
            case LOG_BASE:
                return new LogBaseFragment();
            case LOG_CORRECTIONS:
                return new LogCorrectionFragment();
            default:
                throw new IllegalStateException();
        }
    }

    SharedPreferences getPrefs(Context ctx) {
        return ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
    }

    boolean isEnabled(Context ctx) {
        return getPrefs(ctx).getBoolean(KEY_ENABLE, false);
    }

    /** @return the input written by this log or null */
    private Stream getLoggedInput() {
        switch (this) {
            case LOG_RECEIVER:
                return RECEIVER;
            case LOG_BASE:
                return BASE;
            case LOG_CORRECTIONS:
                return CORRECTIONS;
            default:
                return null;
        }
    }

    /** @return where the data come from or go to */
    String getConnection(Context ctx) {
        final SharedPreferences prefs = getPrefs(ctx);
        return this == GPX
                ? OutputGPXTraceFragment.readSummary(prefs)
                : SettingsHelper.readStreamSummary(
                        ctx.getResources(),
                        StreamType.valueOf(
                                prefs.getString(StreamFragment.KEY_TYPE, StreamType.NONE.name())),
                        prefs);
    }

    int getStateColor(Context ctx, StreamMonitor monitor) {
        return isEnabled(ctx) ? monitor.getColor(monitorId) : StreamMonitor.COLOR_OFF;
    }

    String getStateText(Context ctx, StreamMonitor monitor, boolean serverStarted) {
        int resId;
        if (!isEnabled(ctx)) {
            resId = R.string.streams_not_used;
        } else if (getLoggedInput() != null && !getLoggedInput().isEnabled(ctx)) {
            resId = R.string.streams_input_off;
        } else if (!serverStarted) {
            resId = R.string.solution_view_server_off;
        } else {
            resId = monitor.getTextResId(monitorId);
            if (resId == R.string.stream_state_connected
                    && group != Group.INPUT
                    && StreamType.FILE
                            .name()
                            .equals(getPrefs(ctx).getString(StreamFragment.KEY_TYPE, null))) {
                resId = R.string.stream_state_recording;
            }
        }
        final String text = ctx.getString(resId);
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }
}
