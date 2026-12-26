package gpsplus.rtkgps;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.IntentService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import gpsplus.rtkgps.settings.OutputGPXTraceFragment;
import gpsplus.rtkgps.settings.ProcessingOptions1Fragment;
import gpsplus.rtkgps.settings.SettingsHelper;
import gpsplus.rtkgps.settings.SolutionOutputSettingsFragment;
import gpsplus.rtkgps.settings.StreamBluetoothFragment;
import gpsplus.rtkgps.settings.StreamBluetoothFragment.Value;
import gpsplus.rtkgps.settings.StreamMobileMapperFragment;
import gpsplus.rtkgps.settings.StreamUsbFragment;
import gpsplus.rtkgps.utils.GpsTime;
import gpsplus.rtkgps.utils.Permissions;
import gpsplus.rtkgps.utils.PreciseEphemerisProvider;
import gpsplus.rtkgps.utils.Shapefile;
import gpsplus.rtkgps.view.SolutionView;
import gpsplus.rtklib.RtkCommon;
import gpsplus.rtklib.RtkCommon.Position3d;
import gpsplus.rtklib.RtkControlResult;
import gpsplus.rtklib.RtkServer;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerSettings;
import gpsplus.rtklib.RtkServerSettings.TransportSettings;
import gpsplus.rtklib.RtkServerStreamStatus;
import gpsplus.rtklib.Solution;
import gpsplus.rtklib.constants.EphemerisOption;
import gpsplus.rtklib.constants.GeoidModel;
import gpsplus.rtklib.constants.SolutionStatus;
import gpsplus.rtklib.constants.StreamType;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Locale;

public class RtkNaviService extends IntentService implements LocationListener {

    private String m_pointName = "POINT";

    public RtkNaviService() {
        super(RtkNaviService.class.getSimpleName());
        // TODO Auto-generated constructor stub
    }

    @SuppressWarnings("unused")
    private static final boolean DBG = BuildConfig.DEBUG & true;

    static final String TAG = RtkNaviService.class.getSimpleName();

    public static final String ACTION_START = "gpsplus.rtkgps.RtkNaviService.START";
    public static final String ACTION_STOP = "gpsplus.rtkgps.RtkNaviService.STOP";
    public static final String ACTION_STORE_POINT = "gpsplus.rtkgps.RtkNaviService.STORE_POINT";
    public static final String EXTRA_SESSION_CODE = "gpsplus.rtkgps.RtkNaviService.SESSION_CODE";
    public static final String EXTRA_POINT_NAME = "gpsplus.rtkgps.RtkNaviService.POINT_NAME";
    private static final String RTK_GPS_MOCK_LOC_SERVICE = "RtkGps mock loc service";
    private static final String MM_MAP_HEADER =
            "COMPD_CS[\"WGS 84\",GEOGCS[\"\",DATUM[\"WGS 84\",SPHEROID[\"WGS 84\",6378137,298.257223563],TOWGS84[0,0,0,0,0,0,0]],PRIMEM[\"Greenwich\",0],UNIT[\"Degrees\",0.0174532925199433],AXIS[\"Long\",East],AXIS[\"Lat\",North]],VERT_CS[\"\",VERT_DATUM[\"Ellipsoid\",2002],UNIT[\"Meters\",1],AXIS[\"Height\",Up]]]\r\n";
    private static final String GPS_PROVIDER = LocationManager.GPS_PROVIDER;
    private boolean mHavePoint = false;
    private int NOTIFICATION = R.string.local_service_started;
    private static final String NOTIFICATION_CHANNEL_ID = "rtknavi_service";
    private RtkCommon rtkCommon;
    private GeoidModel mGeoidModel = GeoidModel.EMBEDDED;

    // Binder given to clients
    private final IBinder mBinder = new RtkNaviServiceBinder();

    private static final RtkServer mRtkServer = new RtkServer();

    /** Ephemerides of the last session, so that they need not be collected again */
    private static final String EPHEMERIDES_FILE = "ephemerides.bin";

    /** The native server keeps them while the process lives */
    private static boolean sEphemeridesLoaded;

    /** Stream settings of the running server */
    private static String mStreamSettings;

    public static boolean mbStarted = false;
    private PowerManager.WakeLock mCpuLock;

    private BluetoothToRtklib mBtRover, mBtBase;
    private UsbToRtklib mUsbReceiver;
    private MobileMapperToRtklib mMobileMapperToRtklib;
    private boolean mBoolIsRunning = false;
    private boolean mBoolLocationServiceIsConnected = false;
    private boolean mBoolMockLocationsPref = false;
    private Location mLocationPrec = null;
    private boolean mBoolGenerateGPXTrace = false;
    private GPXTrace mGpxTrace = null;
    private long mLProcessingCycle = 5;
    private String mSessionCode;
    private Shapefile mShapefile;

    @Override
    public void onCreate() {
        super.onCreate();

        final PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        mCpuLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG);
    }

    /** @return code of the new session */
    public static String startServer(Context context) {
        final GpsTime gpsTime = new GpsTime();
        gpsTime.setTime(System.currentTimeMillis());
        final String sessionCode =
                String.format("%s_%s", gpsTime.getStringGpsWeek(), gpsTime.getStringGpsTOW());
        context.startService(
                new Intent(ACTION_START, null, context, RtkNaviService.class)
                        .putExtra(EXTRA_SESSION_CODE, sessionCode));
        return sessionCode;
    }

    public static void stopServer(Context context) {
        context.startService(new Intent(ACTION_STOP, null, context, RtkNaviService.class));
    }

    public boolean isGpxRecording() {
        return mBoolIsRunning && mBoolGenerateGPXTrace;
    }

    /** @return true if the streams were changed after the server was started */
    public boolean isRestartNeeded() {
        return isServiceStarted()
                && mStreamSettings != null
                && !mStreamSettings.equals(SettingsHelper.readStreamsState(this));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            // The system restarted the service after the process died
            Log.v(TAG, "RtkNaviService restarted");
            openSession(String.valueOf(System.currentTimeMillis()));
            processStart();
        } else {
            final String action = intent.getAction();

            if (action.equals(ACTION_START)) {
                if (intent.hasExtra(EXTRA_SESSION_CODE)) {
                    openSession(intent.getStringExtra(EXTRA_SESSION_CODE));
                } else {
                    openSession(String.valueOf(System.currentTimeMillis()));
                }
                processStart();
            } else if (action.equals(ACTION_STOP)) {
                processStop();
                if (mShapefile != null) {
                    mShapefile.close();
                    mShapefile = null;
                }
                if (mHavePoint) {
                    createMapFile();
                }
            } else if (action.equals(ACTION_STORE_POINT)) {
                if (intent.hasExtra(EXTRA_POINT_NAME)) {
                    m_pointName = intent.getStringExtra(EXTRA_POINT_NAME);
                }
                addPointToCRW(m_pointName);
            } else Log.e(TAG, "onStartCommand(): unknown action " + action);
        }
        super.onStartCommand(intent, flags, startId);
        return START_STICKY;
    }

    private void openSession(String sessionCode) {
        if (mShapefile != null) {
            mShapefile.close();
        }
        mSessionCode = sessionCode;
        mHavePoint = false;
        mShapefile =
                new Shapefile(
                        MainActivity.getAndCheckSessionDirectory(mSessionCode),
                        mSessionCode + ".shp");
    }

    @Override
    public IBinder onBind(Intent arg0) {
        // TODO Auto-generated method stub
        return mBinder;
    }

    public final RtkServerStreamStatus getStreamStatus(RtkServerStreamStatus status) {
        return mRtkServer.getStreamStatus(status);
    }

    public final RtkServerObservationStatus getRoverObservationStatus(
            RtkServerObservationStatus status) {
        if (MainActivity.getDemoModeLocation().isInDemoMode() && mbStarted) {
            return MainActivity.getDemoModeLocation().getObservationStatus(status);
        } else {
            return mRtkServer.getRoverObservationStatus(status);
        }
    }

    public final RtkServerObservationStatus getBaseObservationStatus(
            RtkServerObservationStatus status) {
        return mRtkServer.getBaseObservationStatus(status);
    }

    public final RtkServerSettings getServerSettings() {
        return mRtkServer.getServerSettings();
    }

    public void getEphemerisStatus(int counts[]) {
        mRtkServer.getEphemerisStatus(counts);
    }

    /** See {@link RtkServer#readInput(int)} */
    public byte[] readRoverInput() {
        return mRtkServer.readInput(RtkServer.RECEIVER_ROVER);
    }

    public RtkControlResult getRtkStatus(RtkControlResult dst) {
        return mRtkServer.getRtkStatus(dst);
    }

    public static void loadSP3(String file) {
        if (mRtkServer != null) mRtkServer.readSP3(file);
    }

    public static void loadSatAnt(String file) {
        if (mRtkServer != null) mRtkServer.readSatAnt(file);
    }

    public boolean isServiceStarted() {
        return mRtkServer.getStatus() != RtkServerStreamStatus.STATE_CLOSE;
    }

    public int getServerStatus() {
        return mRtkServer.getStatus();
    }

    public Solution[] readSolutionBuffer() {
        return mRtkServer.readSolutionBuffer();
    }

    private void createMapFile() {
        try {
            String sessionDirectory = MainActivity.getAndCheckSessionDirectory(mSessionCode);
            File mapFile = new File(sessionDirectory + File.separator + mSessionCode + ".map");
            if (!mapFile.exists()) {
                mapFile.createNewFile();
            }
            FileWriter mapFileWriter = new FileWriter(mapFile, true);
            BufferedWriter out = new BufferedWriter(mapFileWriter);
            out.write(MM_MAP_HEADER + "\r\n");
            out.write(mSessionCode + ".shp\r\n");
            out.close();
            mapFileWriter.close();
        } catch (IOException e) {
            Log.e(TAG, "Map file not written", e);
            showError(R.string.point_not_saved);
        }
    }

    private void showNoPositionForPoint() {
        showError(R.string.point_no_position);
    }

    private void showError(int textId) {
        Toast.makeText(this, textId, Toast.LENGTH_LONG).show();
    }

    /** @return index of the stream that prevented the start, negative if it was not a stream */
    public int getFailedStream() {
        return mRtkServer.getFailedStream();
    }

    private void addPointToCRW(String pointName) {
        double lat, lon, height, dLat, dLon;
        double Qe[] = new double[9];
        Position3d roverPos;
        int nbSat = 0;

        GpsTime gpsTime = new GpsTime();
        gpsTime.setTime(System.currentTimeMillis());

        if (MainActivity.getDemoModeLocation().isInDemoMode()) {
            DemoModeLocation demoModeLocation = MainActivity.getDemoModeLocation();
            nbSat = demoModeLocation.getNbSat();
            Qe[4] = Math.pow(demoModeLocation.getNAccuracy(), 2);
            Qe[0] = Math.pow(demoModeLocation.getEAccuracy(), 2);
            Qe[8] = Math.pow(demoModeLocation.getVAccuracy(), 2);
            roverPos = demoModeLocation.getPosition();
            if (roverPos == null) {
                showNoPositionForPoint();
                return;
            }
            lat = roverPos.getLat();
            lon = roverPos.getLon();
            dLat = Math.toDegrees(lat);
            dLon = Math.toDegrees(lon);

        } else {
            // The solution buffer is emptied by the map, so it may have nothing to read
            Solution currentSolution = getRtkStatus(null).getSolution();
            if (currentSolution.getSolutionStatus() == SolutionStatus.NONE) {
                showNoPositionForPoint();
                return;
            }
            RtkCommon.Matrix3x3 cov = currentSolution.getQrMatrix();
            Position3d roverEcefPos = currentSolution.getPosition();
            roverPos = RtkCommon.ecef2pos(roverEcefPos);
            lat = roverPos.getLat();
            lon = roverPos.getLon();
            dLat = Math.toDegrees(lat);
            dLon = Math.toDegrees(lon);
            Qe = RtkCommon.covenu(lat, lon, cov).getValues();
            nbSat = currentSolution.getNs();
        }
        height = roverPos.getHeight();
        String currentLine =
                String.format(
                        Locale.ROOT,
                        "%s,%s,%.6f,%.6f,%.3f,%d,%.3f,%.3f,%.1f\n",
                        gpsTime.getStringGpsWeek(),
                        gpsTime.getStringGpsTOW(),
                        dLon,
                        dLat,
                        height,
                        10,
                        0D,
                        0D,
                        0D);
        boolean saved = true;
        try {
            String szSessionDirectory = MainActivity.getAndCheckSessionDirectory(mSessionCode);
            File crwFile = new File(szSessionDirectory + File.separator + mSessionCode + ".crw");
            if (!crwFile.exists()) {
                crwFile.createNewFile();
            }
            FileWriter crwFileWriter = new FileWriter(crwFile, true);
            BufferedWriter out = new BufferedWriter(crwFileWriter);
            out.write(currentLine);
            out.close();
            crwFileWriter.close();
            mHavePoint = true;
        } catch (IOException e) {
            Log.e(TAG, "Point not written", e);
            saved = false;
        }
        if (mShapefile == null
                || !mShapefile.addPoint(
                        pointName,
                        dLon,
                        dLat,
                        height,
                        Math.sqrt(Qe[4] < 0 ? 0 : Qe[4]),
                        Math.sqrt(Qe[0] < 0 ? 0 : Qe[0]),
                        Math.sqrt(Qe[8] < 0 ? 0 : Qe[8]),
                        gpsTime.getGpsWeek(),
                        (long) gpsTime.getSecondsOfWeek(),
                        nbSat)) {
            Log.e(TAG, "Point not added to the shapefile");
            saved = false;
        }
        if (!saved) showError(R.string.point_not_saved);
    }

    /**
     * Class used for the client Binder. Because we know this service always
     * runs in the same process as its clients, we don't need to deal with IPC.
     */
    public class RtkNaviServiceBinder extends Binder {
        public RtkNaviService getService() {
            // Return this instance of UpdateDbService so clients can call
            // public methods
            return RtkNaviService.this;
        }
    }

    public void processStart() {
        final RtkServerSettings settings;

        mbStarted = true;
        try {
            MainActivity.getDemoModeLocation().reset();
            if (MainActivity.getDemoModeLocation().isInDemoMode()) {
                MainActivity.getDemoModeLocation().startDemoMode();
            }
        } catch (NullPointerException e) {
            // TODO Auto-generated catch block
        }
        if (isServiceStarted()) return;

        settings = SettingsHelper.loadSettings(this);
        mStreamSettings = SettingsHelper.readStreamsState(this);

        mRtkServer.setServerSettings(settings);

        if (!sEphemeridesLoaded) {
            sEphemeridesLoaded = true;
            final boolean loaded =
                    mRtkServer.loadEphemerides(new File(getFilesDir(), EPHEMERIDES_FILE));
            Log.i(TAG, "Saved ephemerides loaded: " + loaded);
        }

        if (!mRtkServer.start()) {
            Log.e(TAG, "rtkSrvStart() error");
            return;
        }

        SharedPreferences processPrefs =
                this.getBaseContext()
                        .getSharedPreferences(ProcessingOptions1Fragment.SHARED_PREFS_NAME, 0);
        String ephemVa = processPrefs.getString(ProcessingOptions1Fragment.KEY_SAT_EPHEM_CLOCK, "");
        EphemerisOption ephemerisOption = EphemerisOption.valueOf(ephemVa);
        PreciseEphemerisProvider provider = ephemerisOption.getProvider();
        if (provider != null) {
            final File orbits = provider.getCurrentOrbitFile();
            if (orbits.exists()) loadSP3(orbits.getAbsolutePath());
        }

        startBluetoothPipes();
        startUsb();
        startMobileMapper();

        mCpuLock.acquire();

        Notification notification = createForegroundNotification();
        // Without the permission Android does not let a service of type location start
        int type = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
            if (Permissions.isGranted(this, Manifest.permission.ACCESS_FINE_LOCATION))
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        }
        ServiceCompat.startForeground(this, NOTIFICATION, notification, type);

        SharedPreferences prefs =
                this.getBaseContext()
                        .getSharedPreferences(SolutionOutputSettingsFragment.SHARED_PREFS_NAME, 0);
        mBoolMockLocationsPref =
                prefs.getBoolean(SolutionOutputSettingsFragment.KEY_OUTPUT_MOCK_LOCATION, false);
        prefs =
                this.getBaseContext()
                        .getSharedPreferences(OutputGPXTraceFragment.SHARED_PREFS_NAME, 0);
        mBoolGenerateGPXTrace = prefs.getBoolean(OutputGPXTraceFragment.KEY_ENABLE, false);
        mGpxTrace = null;
        prefs =
                this.getBaseContext()
                        .getSharedPreferences(ProcessingOptions1Fragment.SHARED_PREFS_NAME, 0);
        mLProcessingCycle =
                Long.valueOf(prefs.getString(ProcessingOptions1Fragment.KEY_PROCESSING_CYCLE, "5"));
        if (mBoolMockLocationsPref) {
            if (false
                    && Settings.Secure.getString(
                                    getContentResolver(), Settings.Secure.ALLOW_MOCK_LOCATION)
                            .equals("0")) {
                Log.e(RTK_GPS_MOCK_LOC_SERVICE, "Mock Location is not allowed");
            } else {
                // Connect to Location Services
                LocationManager locationManager =
                        (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                try {
                    locationManager.addTestProvider(
                            GPS_PROVIDER,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            true,
                            0,
                            Criteria.ACCURACY_FINE);
                } catch (Exception e) {
                    Log.e(RTK_GPS_MOCK_LOC_SERVICE, "Mock Location is not allowed");
                }

                try {
                    locationManager.setTestProviderEnabled(GPS_PROVIDER, true);
                } catch (Exception e) {
                    Log.e(RTK_GPS_MOCK_LOC_SERVICE, "Mock Location cannot be enabled", e);
                    showError(R.string.mock_location_error);
                }

                // MainActivity asks for the permission, a service cannot
                if (ActivityCompat.checkSelfPermission(
                                this, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED) {
                    locationManager.requestLocationUpdates(GPS_PROVIDER, 0, 0, this);
                } else {
                    Log.e(RTK_GPS_MOCK_LOC_SERVICE, "No permission for the location");
                }
                Log.i(RTK_GPS_MOCK_LOC_SERVICE, "Mock Location service was started");
            }
        }
        prefs =
                getSharedPreferences(
                        SolutionOutputSettingsFragment.SHARED_PREFS_NAME, MODE_PRIVATE);
        mGeoidModel =
                GeoidModel.fromSetting(
                        prefs.getString(
                                SolutionOutputSettingsFragment.KEY_GEOID_MODEL,
                                GeoidModel.EMBEDDED.name()));
        rtkCommon = new RtkCommon();
        // load satellite antennas
        loadSatAnt(
                MainActivity.getApplicationDirectory()
                        + File.separator
                        + "files"
                        + File.separator
                        + "data"
                        + File.separator
                        + "igs05.atx");
        mBoolIsRunning = true;
    }

    private void processStop() {
        mBoolIsRunning = false;
        mbStarted = false;
        try {
            if (MainActivity.getDemoModeLocation().isInDemoMode()) {
                MainActivity.getDemoModeLocation().stopDemoMode();
            }
            if (mBoolMockLocationsPref) {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                lm.removeTestProvider(GPS_PROVIDER);
            }
        } catch (Exception e) {
            // nothing to do it may appear normally on brutal ending because MainActivity was
            // already shutdown
        }
        stop();
        finalizeGpxTrace();
        stopSelf();
    }

    /** Saves the trace among the other files of the session */
    private void finalizeGpxTrace() {
        final GPXTrace trace = mGpxTrace;
        mGpxTrace = null;
        if (!mBoolGenerateGPXTrace || trace == null) return;

        final String name =
                OutputGPXTraceFragment.readFilename(
                        getSharedPreferences(
                                OutputGPXTraceFragment.SHARED_PREFS_NAME, MODE_PRIVATE));
        final File file = MainActivity.getFileInStorageSessionDirectory(mSessionCode, name);
        if (!trace.writeFile(file)) {
            Toast.makeText(
                            this,
                            getString(R.string.output_streams_gpx_error, file.getPath()),
                            Toast.LENGTH_LONG)
                    .show();
        }
    }

    private void stop() {
        stopForeground(true);
        if (mCpuLock.isHeld()) mCpuLock.release();

        if (isServiceStarted()) {
            mRtkServer.stop();
            if (!mRtkServer.saveEphemerides(new File(getFilesDir(), EPHEMERIDES_FILE))) {
                Log.w(TAG, "Ephemerides not saved");
            }

            stopBluetoothPipes();
            stopUsb();
            stopMobileMapper();
            // Tell the user we stopped.
            Toast.makeText(this, R.string.local_service_stopped, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroy() {
        stop();
    }

    @SuppressWarnings("deprecation")
    private Notification createForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Required for foreground services since Android 8.0
            NotificationChannel channel =
                    new NotificationChannel(
                            NOTIFICATION_CHANNEL_ID,
                            getText(R.string.local_service_label),
                            NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }

        CharSequence text = getText(R.string.local_service_started);

        // The PendingIntent to launch our activity if the user selects this
        // notification
        PendingIntent contentIntent =
                PendingIntent.getActivity(
                        this,
                        0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID);
        builder.setContentTitle(getText(R.string.local_service_label));
        builder.setContentText(text);
        builder.setContentIntent(contentIntent);
        builder.setSmallIcon(R.drawable.ic_launcher);
        builder.setOngoing(true);
        builder.setNumber(100);
        builder.setAutoCancel(false);

        return builder.build();
    }

    private static final int ROVER_DATA_TIMEOUT_MS = 10000;

    /** A base may send rarely */
    private static final int BASE_DATA_TIMEOUT_MS = 60000;

    private class BluetoothCallbacks implements BluetoothToRtklib.Callbacks {

        private int mStreamId;
        private final Handler mHandler;

        public BluetoothCallbacks(int streamId) {
            mStreamId = streamId;
            mHandler = new Handler();
        }

        @Override
        public void onConnected() {
            mHandler.post(
                    new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(
                                            RtkNaviService.this,
                                            R.string.bluetooth_connected,
                                            Toast.LENGTH_SHORT)
                                    .show();
                        }
                    });

            new Thread() {
                @Override
                public void run() {
                    mRtkServer.sendStartupCommands(mStreamId);
                }
            }.start();
        }

        @Override
        public void onStopped() {}

        @Override
        public void onConnectionLost() {
            mHandler.post(
                    new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(
                                            RtkNaviService.this,
                                            R.string.bluetooth_connection_lost,
                                            Toast.LENGTH_SHORT)
                                    .show();
                        }
                    });
        }
    }

    private class UsbCallbacks implements UsbToRtklib.Callbacks {

        private int mStreamId;
        private final Handler mHandler;

        public UsbCallbacks(int streamId) {
            mStreamId = streamId;
            mHandler = new Handler();
        }

        @Override
        public void onConnected() {
            mHandler.post(
                    new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(
                                            RtkNaviService.this,
                                            R.string.usb_connected,
                                            Toast.LENGTH_SHORT)
                                    .show();
                        }
                    });

            new Thread() {
                @Override
                public void run() {
                    mRtkServer.sendStartupCommands(mStreamId);
                }
            }.start();
        }

        @Override
        public void onStopped() {}

        @Override
        public void onConnectionLost() {
            mHandler.post(
                    new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(
                                            RtkNaviService.this,
                                            R.string.usb_connection_lost,
                                            Toast.LENGTH_SHORT)
                                    .show();
                        }
                    });
        }
    }

    private void startBluetoothPipes() {
        final TransportSettings roverSettngs, baseSettings;

        RtkServerSettings settings = mRtkServer.getServerSettings();

        roverSettngs = settings.getInputRover().getTransportSettings();

        if (roverSettngs.getType() == StreamType.BLUETOOTH) {
            StreamBluetoothFragment.Value btSettings = (Value) roverSettngs;
            mBtRover =
                    new BluetoothToRtklib(
                            btSettings.getAddress().toUpperCase(),
                            btSettings.getPath(),
                            ROVER_DATA_TIMEOUT_MS);
            mBtRover.setCallbacks(new BluetoothCallbacks(RtkServer.RECEIVER_ROVER));
            mBtRover.start();
        } else {
            mBtRover = null;
        }

        baseSettings = settings.getInputBase().getTransportSettings();
        if (baseSettings.getType() == StreamType.BLUETOOTH) {
            StreamBluetoothFragment.Value btSettings = (Value) baseSettings;
            mBtBase =
                    new BluetoothToRtklib(
                            btSettings.getAddress(), btSettings.getPath(), BASE_DATA_TIMEOUT_MS);
            mBtBase.setCallbacks(new BluetoothCallbacks(RtkServer.RECEIVER_BASE));
            mBtBase.start();
        } else {
            mBtBase = null;
        }
    }

    private void stopBluetoothPipes() {
        if (mBtRover != null) mBtRover.stop();
        if (mBtBase != null) mBtBase.stop();
        mBtRover = null;
        mBtBase = null;
    }

    private void startMobileMapper() {
        RtkServerSettings settings = mRtkServer.getServerSettings();
        final TransportSettings roverSettings;
        roverSettings = settings.getInputRover().getTransportSettings();
        if (roverSettings.getType() == StreamType.MOBILEMAPPER) {
            StreamMobileMapperFragment.Value mobileMapperSettings =
                    (gpsplus.rtkgps.settings.StreamMobileMapperFragment.Value) roverSettings;
            mMobileMapperToRtklib =
                    new MobileMapperToRtklib(this, mobileMapperSettings, mSessionCode);
            mMobileMapperToRtklib.start();
        }
    }

    private void stopMobileMapper() {
        if (mMobileMapperToRtklib != null) {
            mMobileMapperToRtklib.stop();
            mMobileMapperToRtklib = null;
        }
    }

    private void startUsb() {
        RtkServerSettings settings = mRtkServer.getServerSettings();

        {
            final TransportSettings roverSettings;
            roverSettings = settings.getInputRover().getTransportSettings();
            if (roverSettings.getType() == StreamType.USB) {
                StreamUsbFragment.Value usbSettings =
                        (gpsplus.rtkgps.settings.StreamUsbFragment.Value) roverSettings;
                mUsbReceiver = new UsbToRtklib(this, usbSettings.getPath());
                mUsbReceiver.setSerialLineConfiguration(usbSettings.getSerialLineConfiguration());
                mUsbReceiver.setCallbacks(new UsbCallbacks(RtkServer.RECEIVER_ROVER));
                mUsbReceiver.start();
                return;
            }
        }

        {
            final TransportSettings baseSettings;
            baseSettings = settings.getInputBase().getTransportSettings();
            if (baseSettings.getType() == StreamType.USB) {
                StreamUsbFragment.Value usbSettings =
                        (gpsplus.rtkgps.settings.StreamUsbFragment.Value) baseSettings;
                mUsbReceiver = new UsbToRtklib(this, usbSettings.getPath());
                mUsbReceiver.setSerialLineConfiguration(usbSettings.getSerialLineConfiguration());
                mUsbReceiver.setCallbacks(new UsbCallbacks(RtkServer.RECEIVER_BASE));
                mUsbReceiver.start();
                return;
            }
        }
    }

    private void stopUsb() {
        if (mUsbReceiver != null) {
            mUsbReceiver.stop();
            mUsbReceiver = null;
        }
    }

    /* (non-Javadoc)
     * @see android.app.IntentService#onHandleIntent(android.content.Intent)
     */
    @Override
    protected void onHandleIntent(Intent arg0) {

        while (mBoolIsRunning) {

            {
                try {
                    if (mBoolMockLocationsPref || mBoolGenerateGPXTrace) {
                        RtkControlResult result = getRtkStatus(null);
                        Solution solution = result.getSolution();
                        Position3d positionECEF = solution.getPosition();

                        if (RtkCommon.norm(positionECEF.getValues()) > 0.0) {
                            Position3d positionLatLon = RtkCommon.ecef2pos(positionECEF);

                            if (mBoolMockLocationsPref) {
                                if (mBoolLocationServiceIsConnected
                                        || true) // TO be corrected for Google maps API
                                {
                                    // provide the new location
                                    //   Log.i(RTK_GPS_MOCK_LOCATION_SERVICE,"Mock location is
                                    // "+currentLocation.getLatitude()+"
                                    // "+currentLocation.getLongitude());

                                    // compute accuracy (HRMS)
                                    RtkCommon.Matrix3x3 cov = solution.getQrMatrix();
                                    Position3d roverPos = RtkCommon.ecef2pos(positionECEF);
                                    double lat = roverPos.getLat();
                                    double lon = roverPos.getLon();
                                    double[] Qe = RtkCommon.covenu(lat, lon, cov).getValues();
                                    double HRMS = SolutionView.computeHRMS(Qe);

                                    Location currentLocation =
                                            createLocation(
                                                    Math.toDegrees(positionLatLon.getLat()),
                                                    Math.toDegrees(positionLatLon.getLon()),
                                                    positionLatLon.getHeight(),
                                                    (float) HRMS);

                                    Log.i(
                                            RTK_GPS_MOCK_LOC_SERVICE,
                                            "Mock location is "
                                                    + currentLocation.getLatitude()
                                                    + " "
                                                    + currentLocation.getLongitude()
                                                    + " accuracy "
                                                    + HRMS
                                                    + " m");

                                    LocationManager locationManager =
                                            (LocationManager)
                                                    getSystemService(Context.LOCATION_SERVICE);
                                    try {
                                        locationManager.setTestProviderLocation(
                                                GPS_PROVIDER, currentLocation);
                                    } catch (Exception e) {
                                        Log.i(
                                                RTK_GPS_MOCK_LOC_SERVICE,
                                                "Your device does not support MOCK_LOCATION with provider:"
                                                        + GPS_PROVIDER);
                                    }
                                }
                            }
                            if (mBoolGenerateGPXTrace) {
                                if (mGpxTrace == null) {
                                    mGpxTrace = new GPXTrace();
                                }
                                mGpxTrace.addPoint(
                                        Math.toDegrees(positionLatLon.getLat()),
                                        Math.toDegrees(positionLatLon.getLon()),
                                        positionLatLon.getHeight(),
                                        rtkCommon.getAltitudeCorrection(
                                                positionLatLon.getLat(),
                                                positionLatLon.getLon(),
                                                mGeoidModel.getRtklibId()),
                                        solution.getTime());
                            }
                        }
                    }
                    Thread.sleep(mLProcessingCycle * 1000);

                } catch (InterruptedException e) {
                    mBoolIsRunning = false;
                    Log.i(RTK_GPS_MOCK_LOC_SERVICE, "Mock location service was interrupted");
                }
            }
        }
    }

    @SuppressLint("NewApi")
    public Location createLocation(double lat, double lng, double alt, float accuracy) {
        // Create a new Location
        Location newLocation = new Location(GPS_PROVIDER);
        newLocation.setLatitude(lat);
        newLocation.setLongitude(lng);
        newLocation.setAccuracy(accuracy);
        newLocation.setAltitude(alt);
        newLocation.setTime(System.currentTimeMillis());

        newLocation.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        newLocation.setSpeed(0f);

        if (mLocationPrec == null) {
            newLocation.setBearing(0f);
            newLocation.setSpeed(0f);
            mLocationPrec = newLocation;
        } else {
            // bearingTo() returns -180..180
            newLocation.setBearing((mLocationPrec.bearingTo(newLocation) + 360) % 360);
            final long elapsedNanos =
                    newLocation.getElapsedRealtimeNanos() - mLocationPrec.getElapsedRealtimeNanos();
            if (elapsedNanos > 0) {
                newLocation.setSpeed(
                        (float) (mLocationPrec.distanceTo(newLocation) / (elapsedNanos / 1e9)));
            }
            mLocationPrec = newLocation;
        }

        return newLocation;
    }

    @Override
    public void onLocationChanged(Location arg0) {
        // TODO Auto-generated method stub

    }

    @Override
    public void onProviderDisabled(String arg0) {
        mBoolLocationServiceIsConnected = false;
        Log.i(RTK_GPS_MOCK_LOC_SERVICE, "Mock location provide " + GPS_PROVIDER + " was disabled");
    }

    @Override
    public void onProviderEnabled(String arg0) {
        mBoolLocationServiceIsConnected = true;
        Log.i(RTK_GPS_MOCK_LOC_SERVICE, "Mock location provide " + GPS_PROVIDER + " is enabled");
    }

    @Override
    public void onStatusChanged(String arg0, int arg1, Bundle arg2) {
        // TODO Auto-generated method stub

    }
}
