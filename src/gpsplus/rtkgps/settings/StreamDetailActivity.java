package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import gpsplus.rtkgps.R;

/** Settings of one stream */
public class StreamDetailActivity extends StreamsBaseActivity {

    private static final String EXTRA_STREAM = "stream";

    private Stream mStream;

    static void show(Context ctx, Stream stream) {
        ctx.startActivity(
                new Intent(ctx, StreamDetailActivity.class).putExtra(EXTRA_STREAM, stream.name()));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stream);

        mStream = Stream.valueOf(getIntent().getStringExtra(EXTRA_STREAM));
        setTitle(mStream.titleResId);

        if (savedInstanceState == null) {
            getFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, mStream.createFragment())
                    .commit();
        }
    }

    @Override
    protected void onUpdate(boolean serverStarted) {
        getActionBar().setSubtitle(mStream.getStateText(this, mMonitor, serverStarted));
    }
}
