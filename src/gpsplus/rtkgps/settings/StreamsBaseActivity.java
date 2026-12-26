package gpsplus.rtkgps.settings;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import gpsplus.rtkgps.R;
import gpsplus.rtkgps.RtkNaviService;
import gpsplus.rtkgps.StreamMonitor;

/** Shows the state of the running server and offers to restart it after a change */
abstract class StreamsBaseActivity extends Activity {

    private static final int UPDATE_PERIOD_MS = 500;

    /** Time to send the shutdown commands and to close the Bluetooth connection */
    private static final int RESTART_DELAY_MS = 2500;

    protected final StreamMonitor mMonitor = new StreamMonitor();
    private RtkNaviService mService;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mUpdate =
            new Runnable() {
                @Override
                public void run() {
                    mMonitor.update(mService);
                    findViewById(R.id.restart_banner)
                            .setVisibility(
                                    mService != null && mService.isRestartNeeded()
                                            ? View.VISIBLE
                                            : View.GONE);
                    onUpdate(mService != null && mService.isServiceStarted());
                    mHandler.postDelayed(this, UPDATE_PERIOD_MS);
                }
            };

    private final ServiceConnection mConnection =
            new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder service) {
                    mService = ((RtkNaviService.RtkNaviServiceBinder) service).getService();
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    mService = null;
                }
            };

    /** Called periodically while the screen is visible */
    protected abstract void onUpdate(boolean serverStarted);

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, RtkNaviService.class), mConnection, Context.BIND_AUTO_CREATE);
        findViewById(R.id.restart_button).setOnClickListener(v -> restartServer());
        mUpdate.run();
    }

    @Override
    protected void onStop() {
        super.onStop();
        mHandler.removeCallbacks(mUpdate);
        unbindService(mConnection);
        mService = null;
    }

    private void restartServer() {
        final Context context = getApplicationContext();
        RtkNaviService.stopServer(context);
        // Must run even if this screen is closed in the meantime
        new Handler(Looper.getMainLooper())
                .postDelayed(() -> RtkNaviService.startServer(context), RESTART_DELAY_MS);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
