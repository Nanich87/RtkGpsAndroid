package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;
import gpsplus.rtkgps.R;
import java.util.EnumMap;
import java.util.Map;

/** Input, output or log streams with their current state */
public class StreamsActivity extends StreamsBaseActivity {

    private static final String EXTRA_GROUP = "group";

    private final Map<Stream, View> mCards = new EnumMap<Stream, View>(Stream.class);

    public static void showInputs(Context ctx) {
        show(ctx, Stream.Group.INPUT);
    }

    public static void showOutputs(Context ctx) {
        show(ctx, Stream.Group.OUTPUT);
    }

    public static void showLogs(Context ctx) {
        show(ctx, Stream.Group.LOG);
    }

    private static void show(Context ctx, Stream.Group group) {
        ctx.startActivity(
                new Intent(ctx, StreamsActivity.class).putExtra(EXTRA_GROUP, group.name()));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_streams);

        final String name = getIntent().getStringExtra(EXTRA_GROUP);
        final Stream.Group group = name == null ? Stream.Group.INPUT : Stream.Group.valueOf(name);
        setTitle(group.titleResId);

        final ViewGroup list = findViewById(R.id.streams);
        for (Stream stream : Stream.values()) {
            if (stream.group == group) addCard(list, stream);
        }
    }

    private void addCard(ViewGroup list, Stream stream) {
        final View card = getLayoutInflater().inflate(R.layout.item_stream, list, false);
        final TextView name = card.findViewById(R.id.stream_name);
        name.setText(stream.titleResId);
        name.setCompoundDrawablesWithIntrinsicBounds(stream.iconResId, 0, 0, 0);
        ((TextView) card.findViewById(R.id.stream_info)).setText(stream.infoResId);
        getDot(card).mutate();
        card.setOnClickListener(v -> StreamDetailActivity.show(this, stream));

        final Switch enable = card.findViewById(R.id.stream_enable);
        enable.setContentDescription(getString(stream.titleResId));
        // All switches have the same id, each one is set from the settings
        enable.setSaveEnabled(false);
        enable.setOnClickListener(
                v ->
                        stream.getPrefs(this)
                                .edit()
                                .putBoolean(Stream.KEY_ENABLE, enable.isChecked())
                                .apply());
        list.addView(card);
        mCards.put(stream, card);
    }

    private static GradientDrawable getDot(View card) {
        return (GradientDrawable)
                ((TextView) card.findViewById(R.id.stream_state)).getCompoundDrawables()[0];
    }

    @Override
    protected void onUpdate(boolean serverStarted) {
        for (Map.Entry<Stream, View> e : mCards.entrySet()) {
            final Stream stream = e.getKey();
            final View card = e.getValue();
            final boolean enabled = stream.isEnabled(this);
            final Switch enable = card.findViewById(R.id.stream_enable);
            final TextView connection = card.findViewById(R.id.stream_connection);

            if (enable.isChecked() != enabled && !enable.isPressed()) enable.setChecked(enabled);
            connection.setVisibility(enabled ? View.VISIBLE : View.GONE);
            if (enabled) connection.setText(stream.getConnection(this));
            ((TextView) card.findViewById(R.id.stream_state))
                    .setText(stream.getStateText(this, mMonitor, serverStarted));
            getDot(card).setColor(stream.getStateColor(this, mMonitor));
        }
    }
}
