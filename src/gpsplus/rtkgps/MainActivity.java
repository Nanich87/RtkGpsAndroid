package gpsplus.rtkgps;

import android.Manifest;
import android.app.Activity;
import android.app.Fragment;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.SharedPreferences.OnSharedPreferenceChangeListener;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.graphics.drawable.Drawable;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.preference.PreferenceActivity;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import butterknife.BindView;
import butterknife.ButterKnife;
import gpsplus.ntripcaster.NTRIPCaster;
import gpsplus.rtkgps.settings.NTRIPCasterSettingsFragment;
import gpsplus.rtkgps.settings.ProcessingOptions1Fragment;
import gpsplus.rtkgps.settings.SettingsActivity;
import gpsplus.rtkgps.settings.SettingsArchive;
import gpsplus.rtkgps.settings.SettingsHelper;
import gpsplus.rtkgps.settings.SolutionOutputSettingsFragment;
import gpsplus.rtkgps.settings.StreamsActivity;
import gpsplus.rtkgps.utils.ChangeLog;
import gpsplus.rtkgps.utils.Permissions;
import gpsplus.rtkgps.view.CenteredImageSpan;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import javax.annotation.Nonnull;

public class MainActivity extends Activity implements OnSharedPreferenceChangeListener {

    private static final boolean DBG = BuildConfig.DEBUG & true;
    static final String TAG = MainActivity.class.getSimpleName();

    private static final int REQUEST_PERMISSIONS = 1;
    private static final int REQUEST_ALL_FILES = 2;

    /** The native caster belongs to the process, not to the activity */
    private static NTRIPCaster sCaster;

    private static boolean sCasterRunning;

    /**
     * The serialization (saved instance state) Bundle key representing the
     * current dropdown position.
     */
    private static final String STATE_SELECTED_NAVIGATION_ITEM = "selected_navigation_item";

    public static final String RTKGPS_CHILD_DIRECTORY = "RtkGps/";

    RtkNaviService mRtkService;
    boolean mRtkServiceBound = false;
    private static DemoModeLocation mDemoModeLocation;
    private String mSessionCode;

    @BindView(R.id.drawer_layout)
    DrawerLayout mDrawerLayout;

    @BindView(R.id.navigation_drawer)
    View mNavDrawer;

    @BindView(R.id.navdraw_server_switch)
    Switch mNavDrawerServerSwitch;

    @BindView(R.id.navdraw_ntripcaster_switch)
    Switch mNavDrawerCasterSwitch;

    private TopBar mTopBar;

    private int mNavDraverSelectedItem;
    private static String mApplicationDirectory = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) requestMissingPermissions();

        PackageManager m = getPackageManager();
        String s = getPackageName();
        try {
            PackageInfo p = m.getPackageInfo(s, 0);
            MainActivity.mApplicationDirectory = p.applicationInfo.dataDir;
        } catch (NameNotFoundException e) {
            Log.w(TAG, "Error Package name not found ", e);
        }

        // copy assets/data
        try {
            copyAssetsToApplicationDirectory();
        } catch (IOException e) {
            Log.e(TAG, "Assets not copied", e);
        }
        copyWorkingDirectory();

        mDemoModeLocation = new DemoModeLocation(this.getApplicationContext());

        setContentView(R.layout.activity_main);

        ButterKnife.bind(this);

        toggleCasterSwitch();

        mTopBar =
                new TopBar(
                        this,
                        this::getRtkService,
                        v -> {
                            if (mDrawerLayout.isDrawerOpen(mNavDrawer)) {
                                mDrawerLayout.closeDrawer(mNavDrawer);
                            } else {
                                mDrawerLayout.openDrawer(mNavDrawer);
                            }
                        });

        if (savedInstanceState == null) {
            SettingsHelper.setDefaultValues(this, false);
            proxyIfUsbAttached(getIntent());
            selectDrawerItem(R.id.navdraw_item_status);
            mDrawerLayout.openDrawer(mNavDrawer);
        }

        mNavDrawerServerSwitch.setOnCheckedChangeListener(
                new OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        if (!buttonView.isPressed()) {
                            return;
                        }
                        mDrawerLayout.closeDrawer(mNavDrawer);
                        if (isChecked) {
                            startRtkService();
                        } else {
                            stopRtkService();
                        }
                        invalidateOptionsMenu();
                    }
                });
        // The caster runs on when the activity is recreated, so its state is not taken from the
        // view
        mNavDrawerCasterSwitch.setSaveEnabled(false);
        mNavDrawerCasterSwitch.setChecked(sCasterRunning);
        mNavDrawerCasterSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    mDrawerLayout.closeDrawer(mNavDrawer);
                    if (isChecked) {
                        startCaster();
                    } else {
                        stopCaster();
                    }
                    invalidateOptionsMenu();
                });

        ChangeLog cl = new ChangeLog(this);
        if (cl.firstRun()) cl.getLogDialog().show();
    }

    private static void startCaster() {
        if (sCasterRunning) return;
        if (sCaster == null) {
            sCaster = new NTRIPCaster(getFileStorageDirectory() + "/ntripcaster/conf");
        }
        sCasterRunning = sCaster.start(2101, "none") == 0;
    }

    private void stopCaster() {
        if (!sCasterRunning) return;
        sCasterRunning = false;
        if (getCasterBrutalEnding()) {
            stopRtkService();
            sCaster.stop(1);
            android.os.Process.killProcess(android.os.Process.myPid()); // in case of not stopping
        } else {
            Log.v(TAG, "NTRIPCaster.stop(0)=" + sCaster.stop(0));
        }
    }

    private void toggleCasterSwitch() {
        SharedPreferences casterSolution =
                getSharedPreferences(NTRIPCasterSettingsFragment.SHARED_PREFS_NAME, 0);
        boolean bIsCasterEnabled =
                casterSolution.getBoolean(NTRIPCasterSettingsFragment.KEY_ENABLE_CASTER, false);
        // A running caster can always be stopped
        mNavDrawerCasterSwitch.setEnabled(bIsCasterEnabled || sCasterRunning);
    }

    private boolean getCasterBrutalEnding() {
        SharedPreferences casterSolution =
                getSharedPreferences(NTRIPCasterSettingsFragment.SHARED_PREFS_NAME, 0);
        return casterSolution.getBoolean(
                NTRIPCasterSettingsFragment.KEY_BRUTAL_ENDING_CASTER, true);
    }

    public static DemoModeLocation getDemoModeLocation() {
        return mDemoModeLocation;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!mRtkServiceBound) {
            final Intent intent = new Intent(this, RtkNaviService.class);
            bindService(intent, mConnection, Context.BIND_AUTO_CREATE);
        }
        mTopBar.start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        proxyIfUsbAttached(intent);
    }

    @Override
    protected void onStop() {
        super.onStop();
        mTopBar.stop();

        // Unbind from the service
        if (mRtkServiceBound) {
            unbindService(mConnection);
            mRtkServiceBound = false;
            mRtkService = null;
        }
    }

    @Override
    public void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState.containsKey(STATE_SELECTED_NAVIGATION_ITEM)) {
            mNavDraverSelectedItem = savedInstanceState.getInt(STATE_SELECTED_NAVIGATION_ITEM);
            setNavDrawerItemChecked(mNavDraverSelectedItem);
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mNavDraverSelectedItem != 0) {
            outState.putInt(STATE_SELECTED_NAVIGATION_ITEM, mNavDraverSelectedItem);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.activity_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        boolean serviceActive = mNavDrawerServerSwitch.isChecked();
        menu.findItem(R.id.menu_start_service).setVisible(!serviceActive);
        menu.findItem(R.id.menu_stop_service).setVisible(serviceActive);
        menu.findItem(R.id.menu_add_point).setVisible(serviceActive);
        menu.findItem(R.id.menu_tools).setVisible(true);
        showMenuIcons(menu);
        return super.onPrepareOptionsMenu(menu);
    }

    /** Android hides the icons of this menu, so they are put in the text */
    private void showMenuIcons(Menu menu) {
        final int size = Math.round(20 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < menu.size(); ++i) {
            final MenuItem item = menu.getItem(i);
            final Drawable icon = item.getIcon();
            if (icon == null || item.getTitle() instanceof Spanned) continue;
            icon.setBounds(0, 0, size, size);
            final SpannableString title = new SpannableString("  \u2002" + item.getTitle());
            title.setSpan(new CenteredImageSpan(icon), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            item.setTitle(title);
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {

        switch (item.getItemId()) {
            case R.id.menu_start_service:
                startRtkService();
                break;
            case R.id.menu_stop_service:
                stopRtkService();
                break;
            case R.id.menu_add_point:
                askToAddPointToCrw();
                break;
            case R.id.menu_tools:
                startActivity(new Intent(this, ToolsActivity.class));
                break;
            case R.id.menu_settings:
                mDrawerLayout.openDrawer(mNavDrawer);
                break;
            case R.id.menu_about:
                startActivity(new Intent(this, AboutActivity.class));
                break;
            default:
                return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private void askToAddPointToCrw() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);

        new AlertDialog.Builder(this, R.style.PointNameAlertDialogStyle)
                .setTitle(R.string.point_name_input_title)
                .setView(input)
                .setPositiveButton(
                        R.string.button_ok,
                        (dialog, which) -> {
                            startService(
                                    new Intent(
                                                    RtkNaviService.ACTION_STORE_POINT,
                                                    null,
                                                    this,
                                                    RtkNaviService.class)
                                            .putExtra(
                                                    RtkNaviService.EXTRA_POINT_NAME,
                                                    input.getText().toString()));
                        })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    private void requestMissingPermissions() {
        final List<String> missing = Permissions.getMissing(this);
        if (missing.isEmpty()) {
            requestAllFilesAccess();
        } else {
            ActivityCompat.requestPermissions(
                    this, missing.toArray(new String[0]), REQUEST_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        // No results if the request was interrupted
        if (requestCode != REQUEST_PERMISSIONS || results.length == 0) return;

        final List<String> missing = Permissions.getMissing(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The server works without the notification
            missing.remove(Manifest.permission.POST_NOTIFICATIONS);
        }
        copyWorkingDirectory();
        if (missing.isEmpty()) {
            requestAllFilesAccess();
            return;
        }
        new AlertDialog.Builder(this, R.style.PointNameAlertDialogStyle)
                .setTitle(R.string.permissions_request_title)
                .setMessage(R.string.permissions_request_message)
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(d -> requestAllFilesAccess())
                .show();
    }

    private void requestAllFilesAccess() {
        if (!Permissions.needsAllFilesAccess() || isFinishing()) return;
        new AlertDialog.Builder(this, R.style.PointNameAlertDialogStyle)
                .setTitle(R.string.permissions_request_title)
                .setMessage(R.string.permissions_all_files)
                .setPositiveButton(
                        R.string.permissions_open_settings,
                        (d, which) -> Permissions.openAllFilesAccess(this, REQUEST_ALL_FILES))
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ALL_FILES) copyWorkingDirectory();
    }

    private void copyWorkingDirectory() {
        try {
            copyAssetsToWorkingDirectory();
        } catch (IOException e) {
            Log.e(TAG, "Assets not copied", e);
        }
    }

    private void copyAssetsDirToApplicationDirectory(String sourceDir, File destDir)
            throws IOException {
        final File dir = new File(destDir, sourceDir);
        final byte[] data = new byte[8192];

        for (String fileName : getAssets().list(sourceDir)) {
            final File dest = new File(dir, fileName);
            if (dest.exists()) continue;
            dir.mkdirs();

            try (InputStream input = getAssets().open(sourceDir + File.separator + fileName);
                    OutputStream output = new FileOutputStream(dest)) {
                int count;
                while ((count = input.read(data)) != -1) {
                    output.write(data, 0, count);
                }
            }
        }
    }

    private void copyAssetsToApplicationDirectory() throws IOException {
        copyAssetsDirToApplicationDirectory("data", this.getFilesDir());
        copyAssetsDirToApplicationDirectory("proj4", this.getFilesDir());
    }

    private void copyAssetsToWorkingDirectory() throws IOException {
        copyAssetsDirToApplicationDirectory("ntripcaster", getFileStorageDirectory());
    }

    private void proxyIfUsbAttached(Intent intent) {

        if (intent == null) return;

        if (!UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) return;

        if (DBG) Log.v(TAG, "usb device attached");

        final Intent proxyIntent =
                new Intent(UsbToRtklib.ACTION_USB_DEVICE_ATTACHED).setPackage(getPackageName());
        proxyIntent.putExtras(intent.getExtras());
        sendBroadcast(proxyIntent);
    }

    private void selectDrawerItem(int itemId) {
        switch (itemId) {
            case R.id.navdraw_item_status:
            case R.id.navdraw_item_map:
                setNavDrawerItemFragment(itemId);
                break;
            case R.id.navdraw_item_input_streams:
                showInputStreamSettings();
                break;
            case R.id.navdraw_item_output_streams:
                showOutputStreamSettings();
                break;
            case R.id.navdraw_item_log_streams:
                showLogStreamSettings();
                break;
            case R.id.navdraw_item_processing_options:
            case R.id.navdraw_item_solution_options:
            case R.id.navdraw_item_ntripcaster_options:
                showSettings(itemId);
                break;
            case R.id.navdraw_item_save_settings:
                showSettingsSaveToFile();
                break;
            case R.id.navdraw_item_load_settings:
                showSettingsLoadFromFile();
                break;
            default:
                throw new IllegalStateException();
        }
    }

    private void setNavDrawerItemFragment(int itemId) {
        Fragment fragment;
        mDrawerLayout.closeDrawer(mNavDrawer);

        if (mNavDraverSelectedItem == itemId) {
            return;
        }

        switch (itemId) {
            case R.id.navdraw_item_status:
                fragment = new StatusFragment();
                break;
            case R.id.navdraw_item_map:
                fragment = new MapFragment();
                break;
            default:
                throw new IllegalArgumentException();
        }

        getFragmentManager().beginTransaction().replace(R.id.container, fragment).commit();
        setNavDrawerItemChecked(itemId);
    }

    private void setNavDrawerItemChecked(int itemId) {
        final int[] items =
                new int[] {
                    R.id.navdraw_item_status,
                    R.id.navdraw_item_input_streams,
                    R.id.navdraw_item_output_streams,
                    R.id.navdraw_item_log_streams,
                    R.id.navdraw_item_solution_options,
                    R.id.navdraw_item_solution_options
                };

        for (int i : items) {
            mNavDrawer.findViewById(i).setActivated(itemId == i);
        }
        mNavDraverSelectedItem = itemId;
        mTopBar.setTitle(
                itemId == R.id.navdraw_item_map
                        ? R.string.navdraw_item_map
                        : R.string.navdraw_item_status);
    }

    private void refreshServiceSwitchStatus() {
        boolean serviceActive = mRtkServiceBound && (mRtkService.isServiceStarted());
        mNavDrawerServerSwitch.setChecked(serviceActive);
    }

    private void startRtkService() {
        mSessionCode = RtkNaviService.startServer(this);
        mNavDrawerServerSwitch.setChecked(true);
    }

    public String getSessionCode() {
        return mSessionCode;
    }

    private void stopRtkService() {
        AlertDialog.Builder builder =
                new AlertDialog.Builder(this, R.style.PointNameAlertDialogStyle);
        builder.setTitle(R.string.stop_service_title);
        builder.setMessage(R.string.stop_service_question);
        builder.setIcon(R.drawable.ic_launcher);
        builder.setPositiveButton(
                R.string.button_yes,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int id) {
                        dialog.dismiss();
                        stopRtkServiceConfirmed();
                    }
                });
        builder.setNegativeButton(
                R.string.button_no,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int id) {
                        dialog.dismiss();
                        if (!mNavDrawerServerSwitch.isChecked()) {
                            mNavDrawerServerSwitch.setChecked(true);
                        }
                    }
                });
        AlertDialog alert = builder.create();
        alert.show();
    }

    private void stopRtkServiceConfirmed() {
        RtkNaviService.stopServer(this);
        mNavDrawerServerSwitch.setChecked(false);
    }

    public RtkNaviService getRtkService() {
        return mRtkService;
    }

    private void showSettings(int itemId) {
        final Intent intent = new Intent(this, SettingsActivity.class);
        switch (itemId) {
            case R.id.navdraw_item_processing_options:
                intent.putExtra(
                        PreferenceActivity.EXTRA_SHOW_FRAGMENT,
                        ProcessingOptions1Fragment.class.getName());
                break;
            case R.id.navdraw_item_solution_options:
                intent.putExtra(
                        PreferenceActivity.EXTRA_SHOW_FRAGMENT,
                        SolutionOutputSettingsFragment.class.getName());
                break;
            case R.id.navdraw_item_ntripcaster_options:
                intent.putExtra(
                        PreferenceActivity.EXTRA_SHOW_FRAGMENT,
                        NTRIPCasterSettingsFragment.class.getName());
                break;
            default:
                throw new IllegalStateException();
        }
        startActivity(intent);
    }

    private void showInputStreamSettings() {
        StreamsActivity.showInputs(this);
    }

    private void showOutputStreamSettings() {
        StreamsActivity.showOutputs(this);
    }

    private void showLogStreamSettings() {
        StreamsActivity.showLogs(this);
    }

    private void showSettingsSaveToFile() {
        final File archive = getSettingsArchive();
        try {
            SettingsArchive.save(this, archive);
            displayToast(getString(R.string.navdraw_item_save_settings_finished, archive));
        } catch (IOException e) {
            Log.w(TAG, "Settings not saved", e);
            displayToast(getString(R.string.navdraw_item_save_settings_failed, archive));
        }
    }

    private void showSettingsLoadFromFile() {
        final File archive = getSettingsArchive();
        try {
            SettingsArchive.load(this, archive);
            displayToast(getString(R.string.navdraw_item_load_settings_finished, archive));
        } catch (IOException e) {
            Log.w(TAG, "Settings not loaded", e);
            displayToast(
                    getString(
                            archive.exists()
                                    ? R.string.navdraw_item_load_settings_invalid
                                    : R.string.navdraw_item_load_settings_failed,
                            archive));
        }
    }

    private static File getSettingsArchive() {
        return new File(getFileStorageDirectory(), "settings.zip");
    }

    private void displayToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    public void onNavDrawevItemClicked(View v) {
        selectDrawerItem(v.getId());
    }

    private ServiceConnection mConnection =
            new ServiceConnection() {

                @Override
                public void onServiceConnected(ComponentName className, IBinder service) {
                    // We've bound to LocalService, cast the IBinder and get
                    // LocalService instance
                    RtkNaviService.RtkNaviServiceBinder binder =
                            (RtkNaviService.RtkNaviServiceBinder) service;
                    mRtkService = binder.getService();
                    mRtkServiceBound = true;
                    refreshServiceSwitchStatus();
                    invalidateOptionsMenu();
                }

                @Override
                public void onServiceDisconnected(ComponentName arg0) {
                    mRtkServiceBound = false;
                    mRtkService = null;
                    refreshServiceSwitchStatus();
                    invalidateOptionsMenu();
                }
            };

    @Nonnull
    public static File getFileStorageDirectory() {
        File externalLocation =
                new File(Environment.getExternalStorageDirectory(), RTKGPS_CHILD_DIRECTORY);
        if (!externalLocation.isDirectory()) {
            if (externalLocation.mkdirs()) {
                Log.v(TAG, "Local storage created on external card");
            } else {
                externalLocation =
                        new File(
                                Environment.getExternalStoragePublicDirectory(
                                        Environment.DIRECTORY_DOCUMENTS),
                                RTKGPS_CHILD_DIRECTORY);
                if (!externalLocation.isDirectory()) {
                    if (externalLocation.mkdirs()) {
                        Log.v(TAG, "Local storage created on public storage");
                    } else {
                        externalLocation =
                                new File(
                                        Environment.getDownloadCacheDirectory(),
                                        RTKGPS_CHILD_DIRECTORY);
                        if (!externalLocation.isDirectory()) {
                            if (externalLocation.mkdirs()) {
                                Log.v(TAG, "Local storage created on cache directory");
                            } else {
                                externalLocation =
                                        new File(
                                                Environment.getDataDirectory(),
                                                RTKGPS_CHILD_DIRECTORY);
                                if (!externalLocation.isDirectory()) {
                                    if (externalLocation.mkdirs()) {
                                        Log.v(TAG, "Local storage created on data storage");
                                    } else {
                                        Log.e(TAG, "NO WAY TO CREATE FILE SOTRAGE?????");
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return externalLocation;
    }

    @Nonnull
    public static File getFileInStorageDirectory(String nameWithExtension) {
        return new File(
                Environment.getExternalStorageDirectory(),
                RTKGPS_CHILD_DIRECTORY + nameWithExtension);
    }

    public static String getAndCheckSessionDirectory(String code) {
        String szSessionDirectory = MainActivity.getFileStorageDirectory() + File.separator + code;
        File fsessionDirectory = new File(szSessionDirectory);
        if (!fsessionDirectory.exists()) {
            fsessionDirectory.mkdirs();
        }
        return szSessionDirectory;
    }

    public static File getFileInStorageSessionDirectory(String code, String nameWithExtension) {
        String szSessionDirectory = MainActivity.getAndCheckSessionDirectory(code);
        return new File(szSessionDirectory + File.separator + nameWithExtension);
    }

    @Nonnull
    public static File getLocalSocketPath(Context ctx, String socketName) {
        return ctx.getFileStreamPath(socketName);
    }

    public static String getApplicationDirectory() {
        return MainActivity.mApplicationDirectory;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (NTRIPCasterSettingsFragment.KEY_ENABLE_CASTER.equals(key)) {
            toggleCasterSwitch();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        getSharedPreferences(NTRIPCasterSettingsFragment.SHARED_PREFS_NAME, MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Not notified of the changes on the settings screen
        toggleCasterSwitch();
        getSharedPreferences(NTRIPCasterSettingsFragment.SHARED_PREFS_NAME, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(this);
    }
}
