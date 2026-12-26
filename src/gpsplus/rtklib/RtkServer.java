package gpsplus.rtklib;

import android.os.SystemClock;
import gpsplus.rtkgps.MainActivity;
import java.io.File;
import javax.annotation.Nonnull;
import proguard.annotation.Keep;

public class RtkServer {

    /* mObject is used by native code, do not remove or rename */
    @Keep private long mObject;

    public static final int RECEIVER_ROVER = 0;
    public static final int RECEIVER_BASE = 1;
    public static final int RECEIVER_EPHEM = 2;

    /**
     * Status: {@link RtkServerStreamStatus.STATE_CLOSE},
     * {@link RtkServerStreamStatus.STATE_WAIT},
     * {@link RtkServerStreamStatus.STATE_ACTIVE}.
     */
    private int mStatus;

    /** 0 started, 1..8 number of the stream that could not be opened, -1 other error */
    private int mStartResult;

    /** RTKLIB keeps the last solution when the rover data stop */
    private static final int SOLUTION_TIMEOUT_MS = 15000;

    private long mLastSolutionTime, mLastSolutionChange;

    private final Solution.SolutionBuffer mSolutionBuffer;

    private RtkServerSettings mSettings;

    public RtkServer() {
        _create();
        mStatus = RtkServerStreamStatus.STATE_CLOSE;
        mSolutionBuffer = new Solution.SolutionBuffer();
        mSettings = new RtkServerSettings();
    }

    public boolean start() {
        mStartResult =
                _rtksvrstart(
                        mSettings.getServerCycleMs(),
                        mSettings.getBufferSize(),
                        mSettings.getStreamTypes(),
                        mSettings.getStreamPaths(),
                        mSettings.getInputStreamFormats(),
                        mSettings.getNavMessageSelect(),
                        mSettings.getInputStreamCommandsAtStartup(),
                        mSettings.getInputStreamReceiverOption(),
                        mSettings.getNmeaRequestCycle(),
                        mSettings.getNmeaRequestType(),
                        mSettings.getTransmittedPos().getValues(),
                        mSettings.getProcessingOptions().getNative(),
                        mSettings.getSolutionOptions1().getNative(),
                        mSettings.getSolutionOptions2().getNative());

        final boolean started = mStartResult == 0;
        mStatus = started ? RtkServerStreamStatus.STATE_WAIT : RtkServerStreamStatus.STATE_ERROR;
        return started;
    }

    /** @return index of the stream that prevented the start, negative if it was not a stream */
    public int getFailedStream() {
        return mStartResult > 0 ? mStartResult - 1 : -1;
    }

    public void stop() {
        _stop(mSettings.getInputStreamCommandsAtShutdown());
        mStatus = RtkServerStreamStatus.STATE_CLOSE;
    }

    public RtkServerStreamStatus getStreamStatus(RtkServerStreamStatus status) {
        if (status == null) status = new RtkServerStreamStatus();
        _getStreamStatus(status);
        // XXX
        if ((mStatus == RtkServerStreamStatus.STATE_WAIT)
                && (status.getInputRoverStatus() > RtkServerStreamStatus.STATE_WAIT))
            mStatus = RtkServerStreamStatus.STATE_ACTIVE;
        return status;
    }

    public RtkServerObservationStatus getBaseObservationStatus(RtkServerObservationStatus status) {
        return getObservationStatus(RtkServer.RECEIVER_BASE, status);
    }

    public RtkServerObservationStatus getRoverObservationStatus(RtkServerObservationStatus status) {
        return getObservationStatus(RtkServer.RECEIVER_ROVER, status);
    }

    public RtkServerObservationStatus getEphemObservationStatus(RtkServerObservationStatus status) {
        return getObservationStatus(RtkServer.RECEIVER_EPHEM, status);
    }

    /**
     * @return Status: {@link RtkServerStreamStatus.STATE_CLOSE},
     * {@link RtkServerStreamStatus.STATE_WAIT},
     * {@link RtkServerStreamStatus.STATE_ACTIVE}.
     */
    public int getStatus() {
        return mStatus;
    }

    /**
     * XXX
     */
    public Solution[] readSolutionBuffer() {
        _readSolutionBuffer(mSolutionBuffer);
        return mSolutionBuffer.get();
    }

    public RtkControlResult getRtkStatus(RtkControlResult dst) {
        if (dst == null) dst = new RtkControlResult();
        _getRtkStatus(dst);
        dst.setOutdated(isSolutionOld(dst.getSolution()));
        return dst;
    }

    private synchronized boolean isSolutionOld(Solution solution) {
        final long time = solution.getTime().getGpsTimeMillis();
        final long now = SystemClock.elapsedRealtime();
        if (time != mLastSolutionTime) {
            mLastSolutionTime = time;
            mLastSolutionChange = now;
        }
        return now - mLastSolutionChange > SOLUTION_TIMEOUT_MS;
    }

    /** Only for a stopped server */
    public boolean saveEphemerides(@Nonnull File file) {
        final File temp = new File(file.getPath() + ".tmp");
        return _saveEphemerides(temp.getPath()) && temp.renameTo(file);
    }

    /** Only for a stopped server. Old ephemerides are dropped at the start. */
    public boolean loadEphemerides(@Nonnull File file) {
        return _loadEphemerides(file.getPath());
    }

    public void setServerSettings(RtkServerSettings settings) {
        if (mStatus != RtkServerStreamStatus.STATE_CLOSE) throw new IllegalStateException();
        mSettings.setValues(settings);
    }

    public final RtkServerSettings getServerSettings() {
        return mSettings;
    }

    private RtkServerObservationStatus getObservationStatus(
            int receiver, RtkServerObservationStatus status) {
        if (status == null) {
            status = new RtkServerObservationStatus(receiver);
        } else {
            status.setReceiver(receiver);
        }
        _getObservationStatus(receiver, status.getNative());
        return status;
    }

    /**
     * Observed rover satellites of the enabled systems, and how many of them
     * have a valid ephemeris.
     * @param counts 8 elements: GPS, GPS with ephemeris, then the same for
     * GLONASS, Galileo and BeiDou
     */
    public void getEphemerisStatus(int counts[]) {
        _getEphemerisStatus(counts);
    }

    /**
     * Bytes received since the previous call, or since the start of the server.
     * Bytes that do not fit in the buffer of the server are lost.
     */
    @Nonnull
    public byte[] readInput(int receiver) {
        final byte[] data = _readInput(receiver);
        return data == null ? new byte[0] : data;
    }

    public void sendStartupCommands(int stream) {
        String cmds[] = mSettings.getInputStreamCommandsAtStartup();
        switch (stream) {
            case RECEIVER_ROVER:
                cmds[1] = cmds[2] = null;
                break;
            case RECEIVER_BASE:
                cmds[0] = cmds[2] = null;
                break;
            case RECEIVER_EPHEM:
                cmds[0] = cmds[1] = null;
                break;
        }
        if (cmds[0] != null || cmds[1] != null || cmds[2] != null) {
            _writeCommands(cmds);
        }
    }

    public void readSP3(String file) {
        _readsp3(file);
    }

    public void readSatAnt(String file) {
        _readsatant(file);
    }

    @Nonnull
    // getPathInStorageDirectory() is used by native code, do not remove or rename
    public static String getPathInStorageDirectory(@Nonnull String filename) {
        return new File(MainActivity.getFileStorageDirectory(), filename).getAbsolutePath();
    }

    @Override
    protected void finalize() throws Throwable {
        _destroy();
        super.finalize();
    }

    private native void _stop(String cmds[]);

    private native void _create();

    private native void _destroy();

    private native void _getStreamStatus(RtkServerStreamStatus status);

    private native void _getObservationStatus(
            int receiver, RtkServerObservationStatus.Native status);

    private native void _getRtkStatus(RtkControlResult dst);

    private native void _readSolutionBuffer(Solution.SolutionBuffer dst);

    private native void _getEphemerisStatus(int counts[]);

    private native byte[] _readInput(int stream);

    private native boolean _saveEphemerides(String file);

    private native boolean _loadEphemerides(String file);

    private native void _writeCommands(String cmds[]);

    /**
     * Start rtk server thread
     * @param cycle     server cycle (ms)
     * @param buffsize  input buffer size (bytes)
     * @param strs      stream types (STR_???)
     *					types[0]=input stream rover
     *					types[1]=input stream base station
     *					types[2]=input stream correction
     *					types[3]=output stream solution 1
     * 					types[4]=output stream solution 2
     *					types[5]=log stream rover
     *				 	types[6]=log stream base station
     *					types[7]=log stream correction
     * @param paths		input stream paths
     * @param format	input stream formats (STRFMT_???)
     * 					format[0]=input stream rover
     * 					format[1]=input stream base station
     * 					format[2]=input stream correction
     * @param navsel	ephemeris select (0:all,1:rover,2:base,3:corr)
     * @param cmds		input stream start commands
     * 					cmds[0]=input stream rover (NULL: no command)
     * 					cmds[1]=input stream base (NULL: no command)
     * 					cmds[2]=input stream corr (NULL: no command)
     * @param rcvopts	receiver options
     * 					rcvopt[0]=receiver option rover
     * 					rcvopt[1]=receiver option base
     * 					rcvopt[2]=receiver option corr
     * @param nmeacycle nmea request cycle (ms) (0:no request)
     * @param nmeareq   nmea request type (0:no,1:base pos,2:single sol)
     * @param nmeapos	transmitted nmea position (ecef) (m)
     * @param procopt   processing options
     * @param solopt_1  solution 1 options
     * @oaram solopt_2   solution 2 options
     */
    private native int _rtksvrstart(
            int cycle,
            int buffsize,
            int strs[],
            String paths[],
            int format[],
            int navsel,
            String cmds[],
            String rcvopts[],
            int nmeacycle,
            int nmeareq,
            double nmeapos[],
            ProcessingOptions.Native procopt,
            SolutionOptions.Native solopt_1,
            SolutionOptions.Native solopt_2);

    private native void _readsp3(String file);

    private native void _readsatant(String file);
}
