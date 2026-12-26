package gpsplus.rtkgps;

import android.app.Activity;
import android.app.Fragment;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PointF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import butterknife.BindView;
import butterknife.ButterKnife;
import gpsplus.rtkgps.view.GTimeView;
import gpsplus.rtkgps.view.ScaleBarView;
import gpsplus.rtkgps.view.SolutionView;
import gpsplus.rtklib.RtkCommon;
import gpsplus.rtklib.RtkCommon.Position3d;
import gpsplus.rtklib.RtkControlResult;
import gpsplus.rtklib.RtkServerStreamStatus;
import gpsplus.rtklib.Solution;
import gpsplus.rtklib.constants.SolutionStatus;
import java.util.Timer;
import java.util.TimerTask;
import okhttp3.OkHttpClient;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.gestures.MoveGestureDetector;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.module.http.HttpRequestUtil;

public class MapFragment extends Fragment {

    static final String TAG = MapFragment.class.getSimpleName();

    private static final String SHARED_PREFS_NAME = "map";
    private static final String PREFS_MAP_MODE = "map_mode";
    private static final String PREFS_LATITUDE = "latitude";
    private static final String PREFS_LONGITUDE = "longitude";
    private static final String PREFS_ZOOM = "zoom";

    /** Below this zoom the position is not visible on the map */
    private static final double MIN_USEFUL_ZOOM = 5;

    private static final double DEFAULT_ZOOM = 18;

    private static final int UPDATE_PERIOD_MS = 1000;

    /** The map servers ask the apps to identify themselves */
    private static final String USER_AGENT =
            "RtkGpsPlus/"
                    + BuildConfig.VERSION_NAME.replaceAll("[^A-Za-z0-9.]+", "-")
                    + " (Android; "
                    + BuildConfig.APPLICATION_ID
                    + ")";

    private enum MapMode {
        OPENFREEMAP(
                "https://tiles.openfreemap.org/styles/liberty",
                R.id.menu_map_mode_openfreemap,
                R.string.map_attribution_openfreemap),
        OPENSTREETMAP(
                "asset://map/openstreetmap.json",
                R.id.menu_map_mode_osm,
                R.string.map_attribution_osm);

        final String mStyleUri;
        final int mMenuId, mAttributionId;

        MapMode(String styleUri, int menuId, int attributionId) {
            mStyleUri = styleUri;
            mMenuId = menuId;
            mAttributionId = attributionId;
        }
    }

    private static boolean sHttpConfigured;

    private Timer mStreamStatusUpdateTimer;
    private final RtkControlResult mRtkStatus = new RtkControlResult();
    private final SolutionTrack mTrack = new SolutionTrack();

    @BindView(R.id.map_container)
    ViewGroup mMapViewContainer;

    @BindView(R.id.gtimeView)
    GTimeView mGTimeView;

    @BindView(R.id.solutionView)
    SolutionView mSolutionView;

    @BindView(R.id.map_attribution)
    TextView mAttributionView;

    @BindView(R.id.map_scale_bar)
    ScaleBarView mScaleBarView;

    @BindView(R.id.map_panel)
    View mPanelView;

    @BindView(R.id.map_follow)
    View mFollowButton;

    private MapView mMapView;

    /** null until the map is ready */
    private MapLibreMap mMap;

    private MapMode mMapMode = MapMode.OPENFREEMAP;

    /** Keep the position in the center, until the user moves the map */
    private boolean mFollow = true;

    private LatLng mLastPosition;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(
            LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final Context context = inflater.getContext();

        MapLibre.getInstance(context.getApplicationContext());
        configureHttp();

        final View v = inflater.inflate(R.layout.fragment_map, container, false);
        ButterKnife.bind(this, v);

        mMapView = new MapView(context);
        mMapViewContainer.addView(
                mMapView,
                0,
                new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mMapView.onCreate(savedInstanceState);

        final MapView mapView = mMapView;
        mapView.getMapAsync(
                map -> {
                    // The view can be gone before the map is ready
                    if (mMapView == mapView) onMapReady(map);
                });

        mFollowButton.setOnClickListener(
                view -> {
                    setFollow(true);
                    moveToPosition();
                });
        setFollow(mFollow);

        // The panel changes its height with the coordinate format
        mPanelView.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (bottom - top != oldBottom - oldTop) updateMapPadding();
                });

        return v;
    }

    private static void configureHttp() {
        if (sHttpConfigured) return;
        sHttpConfigured = true;
        HttpRequestUtil.setOkHttpClient(
                new OkHttpClient.Builder()
                        .addNetworkInterceptor(
                                chain ->
                                        chain.proceed(
                                                chain.request()
                                                        .newBuilder()
                                                        .header("User-Agent", USER_AGENT)
                                                        .build()))
                        .build());
    }

    private void onMapReady(MapLibreMap map) {
        mMap = map;

        final float density = getResources().getDisplayMetrics().density;
        map.getUiSettings().setLogoEnabled(false);
        // The attribution is always visible in a separate view
        map.getUiSettings().setAttributionEnabled(false);
        map.getUiSettings().setTiltGesturesEnabled(false);
        map.getUiSettings().setCompassGravity(Gravity.TOP | Gravity.LEFT);
        map.getUiSettings().setCompassMargins((int) (8 * density), (int) (8 * density), 0, 0);

        map.addOnCameraMoveListener(this::updateScaleBar);
        map.addOnCameraIdleListener(this::updateScaleBar);
        map.addOnMoveListener(
                new MapLibreMap.OnMoveListener() {
                    @Override
                    public void onMoveBegin(MoveGestureDetector detector) {
                        setFollow(false);
                    }

                    @Override
                    public void onMove(MoveGestureDetector detector) {}

                    @Override
                    public void onMoveEnd(MoveGestureDetector detector) {}
                });

        updateMapPadding();
        loadMapPreferences();
        if (mLastPosition != null) moveToPosition();
    }

    @Override
    public void onStart() {
        super.onStart();
        mMapView.onStart();

        mStreamStatusUpdateTimer = new Timer();
        mStreamStatusUpdateTimer.scheduleAtFixedRate(
                new TimerTask() {
                    final Runnable updateStatusRunnable = MapFragment.this::updateStatus;

                    @Override
                    public void run() {
                        Activity a = getActivity();
                        if (a == null) return;
                        a.runOnUiThread(updateStatusRunnable);
                    }
                },
                200,
                UPDATE_PERIOD_MS);
    }

    @Override
    public void onResume() {
        super.onResume();
        mMapView.onResume();
    }

    @Override
    public void onPause() {
        saveMapPreferences();
        mMapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        mStreamStatusUpdateTimer.cancel();
        mStreamStatusUpdateTimer = null;
        mMapView.onStop();
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mMapView != null) mMapView.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mMapView != null) mMapView.onLowMemory();
    }

    @Override
    public void onDestroyView() {
        mTrack.detach();
        mMap = null;
        mMapView.onDestroy();
        mMapView = null;
        super.onDestroyView();
    }

    @Override
    public void onCreateOptionsMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.fragment_map, menu);
    }

    @Override
    public void onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);
        menu.findItem(mMapMode.mMenuId).setChecked(true);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        for (MapMode mode : MapMode.values()) {
            if (mode.mMenuId == item.getItemId()) {
                setMapMode(mode);
                return true;
            }
        }
        return super.onOptionsItemSelected(item);
    }

    void updateStatus() {
        final MainActivity ma = (MainActivity) getActivity();
        final int serverStatus;

        if (ma == null || mMapView == null) return;

        final RtkNaviService rtks = ma.getRtkService();
        if (rtks == null) {
            serverStatus = RtkServerStreamStatus.STATE_CLOSE;
        } else {
            rtks.getRtkStatus(mRtkStatus);
            serverStatus = rtks.getServerStatus();
            mTrack.addSolutions(rtks.readSolutionBuffer());
            updatePosition(mRtkStatus.getSolution());
            mGTimeView.setTime(mRtkStatus.getSolution().getTime());
        }
        mSolutionView.setStats(mRtkStatus, serverStatus != RtkServerStreamStatus.STATE_CLOSE);
    }

    private void updatePosition(Solution solution) {
        final Position3d pos;
        final double accuracy;
        final SolutionStatus status;

        if (MainActivity.getDemoModeLocation().isInDemoMode() && RtkNaviService.mbStarted) {
            pos = MainActivity.getDemoModeLocation().getPosition();
            if (pos == null) return;
            accuracy = 0;
            status = SolutionStatus.INTERNAL;
        } else {
            status = solution.getSolutionStatus();
            if (status == SolutionStatus.NONE) return;
            pos = RtkCommon.ecef2pos(solution.getPosition());
            // The same value as in the solution panel
            accuracy = SolutionView.computeHRMS(solution);
        }

        final double lat = Math.toDegrees(pos.getLat());
        final double lon = Math.toDegrees(pos.getLon());
        mLastPosition = new LatLng(lat, lon);
        mTrack.setPosition(lat, lon, accuracy, status);
        if (mFollow) moveToPosition();
    }

    private void setFollow(boolean follow) {
        mFollow = follow;
        mFollowButton.setVisibility(follow ? View.GONE : View.VISIBLE);
    }

    private void moveToPosition() {
        if (mMap == null || mLastPosition == null) return;
        if (mMap.getCameraPosition().zoom < MIN_USEFUL_ZOOM) {
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(mLastPosition, DEFAULT_ZOOM));
        } else {
            mMap.moveCamera(CameraUpdateFactory.newLatLng(mLastPosition));
        }
    }

    /** The center of the map is in the middle of the part above the panel */
    private void updateMapPadding() {
        if (mMap == null) return;
        mMap.setPadding(0, mScaleBarView.getTop(), 0, mPanelView.getHeight());
        if (mFollow) moveToPosition();
    }

    private void updateScaleBar() {
        if (mMap == null || mMapView == null) return;
        final float y = mMapView.getHeight() / 2f;
        final float width = mMapView.getWidth();
        if (width <= 0) return;
        final LatLng left = mMap.getProjection().fromScreenLocation(new PointF(0, y));
        final LatLng right = mMap.getProjection().fromScreenLocation(new PointF(width, y));
        mScaleBarView.setMetersPerPixel(
                SolutionTrack.distance(
                                left.getLatitude(), left.getLongitude(),
                                right.getLatitude(), right.getLongitude())
                        / width);
    }

    private void setMapMode(MapMode mode) {
        mMapMode = mode;
        mAttributionView.setText(mode.mAttributionId);
        if (mMap == null) return;
        mTrack.detach();
        mMap.setStyle(
                new Style.Builder().fromUri(mode.mStyleUri),
                style -> {
                    if (mMap != null) mTrack.attach(style);
                });
    }

    private void saveMapPreferences() {
        // Do not overwrite the settings before they are loaded
        if (mMap == null) return;
        final CameraPosition camera = mMap.getCameraPosition();
        if (camera.target == null) return;
        getActivity()
                .getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREFS_MAP_MODE, mMapMode.name())
                .putString(PREFS_LATITUDE, Double.toString(camera.target.getLatitude()))
                .putString(PREFS_LONGITUDE, Double.toString(camera.target.getLongitude()))
                .putString(PREFS_ZOOM, Double.toString(camera.zoom))
                .apply();
    }

    private void loadMapPreferences() {
        final SharedPreferences prefs =
                getActivity().getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE);

        MapMode mode = MapMode.OPENFREEMAP;
        try {
            mode = MapMode.valueOf(prefs.getString(PREFS_MAP_MODE, mode.name()));
            mMap.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                            new LatLng(
                                    Double.parseDouble(prefs.getString(PREFS_LATITUDE, "0")),
                                    Double.parseDouble(prefs.getString(PREFS_LONGITUDE, "0"))),
                            Double.parseDouble(prefs.getString(PREFS_ZOOM, "1"))));
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        }
        setMapMode(mode);
    }
}
