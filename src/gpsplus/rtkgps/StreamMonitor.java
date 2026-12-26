package gpsplus.rtkgps;

import android.graphics.Color;
import android.os.SystemClock;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerStreamStatus;
import javax.annotation.Nullable;

/** State of the streams of the running server */
public class StreamMonitor {

    public static final int ROVER = 0;
    public static final int BASE = 1;
    public static final int CORRECTION = 2;
    public static final int SOLUTION1 = 3;
    public static final int SOLUTION2 = 4;
    public static final int GPX = 5;
    public static final int LOG_ROVER = 6;
    public static final int LOG_BASE = 7;
    public static final int LOG_CORRECTION = 8;

    /** A connected stream without new observations for this long has a problem */
    private static final int DATA_TIMEOUT_MS = 15000;

    private static final int COLOR_OK = Color.rgb(0x00, 0xc8, 0x53);
    private static final int COLOR_WAIT = Color.rgb(0xff, 0x98, 0x00);
    private static final int COLOR_ERROR = Color.rgb(0xf4, 0x43, 0x36);
    public static final int COLOR_OFF = Color.rgb(0x75, 0x75, 0x75);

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

    private final RtkServerStreamStatus mStreams = new RtkServerStreamStatus();
    private final DataWatch mRover = new DataWatch(), mBase = new DataWatch();
    private boolean mRoverReceiving, mBaseReceiving, mGpxRecording;

    /** @param service null if the service is not bound */
    public void update(@Nullable RtkNaviService service) {
        if (service != null && service.isServiceStarted()) {
            service.getStreamStatus(mStreams);
            service.getRoverObservationStatus(mRover.mObservations);
            service.getBaseObservationStatus(mBase.mObservations);
            mRoverReceiving = mRover.isReceiving();
            mBaseReceiving = mBase.isReceiving();
            mGpxRecording = service.isGpxRecording();
        } else {
            mStreams.clear();
            mRoverReceiving = mBaseReceiving = mGpxRecording = false;
        }
    }

    RtkServerStreamStatus getStreams() {
        return mStreams;
    }

    private int getState(int stream) {
        switch (stream) {
            case ROVER:
                return mStreams.getInputRoverStatus();
            case BASE:
                return mStreams.getInputBaseStatus();
            case CORRECTION:
                return mStreams.getInputCorrectionStatus();
            case SOLUTION1:
                return mStreams.getOutputSolution1Status();
            case SOLUTION2:
                return mStreams.getOutputSolution2Status();
            case GPX:
                return mGpxRecording
                        ? RtkServerStreamStatus.STATE_ACTIVE
                        : RtkServerStreamStatus.STATE_CLOSE;
            case LOG_ROVER:
                return mStreams.getLogRoverStatus();
            case LOG_BASE:
                return mStreams.getLogBaseStatus();
            case LOG_CORRECTION:
                return mStreams.getLogCorrectionStatus();
            default:
                throw new IllegalArgumentException();
        }
    }

    /** @return true if data arrive, for the other streams only the connection is known */
    private boolean isReceiving(int stream) {
        if (stream == ROVER) return mRoverReceiving;
        return stream != BASE || mBaseReceiving;
    }

    public int getColor(int stream) {
        final int state = getState(stream);
        if (state == RtkServerStreamStatus.STATE_ERROR) return COLOR_ERROR;
        if (state == RtkServerStreamStatus.STATE_CLOSE) return COLOR_OFF;
        return isReceiving(stream) && state >= RtkServerStreamStatus.STATE_CONNECT
                ? COLOR_OK
                : COLOR_WAIT;
    }

    public int getTextResId(int stream) {
        final int state = getState(stream);
        if (stream == GPX && mGpxRecording) return R.string.stream_state_recording;
        if ((stream != ROVER && stream != BASE) || state < RtkServerStreamStatus.STATE_CONNECT)
            return getStateText(state);
        return isReceiving(stream)
                ? R.string.stream_state_receiving
                : R.string.stream_state_no_data;
    }

    static int getStateText(int state) {
        switch (state) {
            case RtkServerStreamStatus.STATE_ERROR:
                return R.string.stream_state_error;
            case RtkServerStreamStatus.STATE_CLOSE:
                return R.string.stream_state_off;
            case RtkServerStreamStatus.STATE_WAIT:
                return R.string.stream_state_connecting;
            default:
                return R.string.stream_state_connected;
        }
    }
}
