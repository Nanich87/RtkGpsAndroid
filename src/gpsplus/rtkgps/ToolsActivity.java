package gpsplus.rtkgps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import gpsplus.rtkgps.settings.SolutionOutputSettingsFragment;
import gpsplus.rtkgps.utils.GeoidInstaller;
import gpsplus.rtklib.constants.GeoidModel;

/** Installs and deletes the geoid models */
public class ToolsActivity extends Activity {

    private static final int UPDATE_PERIOD_MS = 300;

    private final View[] mCards = new View[GeoidInstaller.values().length];

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mUpdate =
            new Runnable() {
                @Override
                public void run() {
                    updateCards();
                    mHandler.postDelayed(this, UPDATE_PERIOD_MS);
                }
            };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tools);

        final ViewGroup list = findViewById(R.id.tools_geoids);
        for (GeoidInstaller geoid : GeoidInstaller.values()) {
            final View card = getLayoutInflater().inflate(R.layout.item_geoid, list, false);
            ((TextView) card.findViewById(R.id.geoid_name)).setText(geoid.nameResId);
            ((TextView) card.findViewById(R.id.geoid_info)).setText(geoid.infoResId);
            card.findViewById(R.id.geoid_button).setOnClickListener(v -> onButtonClicked(geoid));
            list.addView(card);
            mCards[geoid.ordinal()] = card;
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        mUpdate.run();
    }

    @Override
    protected void onStop() {
        super.onStop();
        mHandler.removeCallbacks(mUpdate);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void onButtonClicked(GeoidInstaller geoid) {
        if (geoid.isRunning()) {
            geoid.cancel();
        } else if (geoid.isInstalled()) {
            new AlertDialog.Builder(this)
                    .setTitle(geoid.nameResId)
                    .setMessage(
                            isSelected(geoid)
                                    ? R.string.tools_delete_selected
                                    : R.string.tools_delete_question)
                    .setPositiveButton(
                            R.string.tools_delete,
                            (dialog, which) -> {
                                geoid.delete();
                                updateCards();
                            })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            geoid.start();
        }
        updateCards();
    }

    /** @return true if the altitude on the screen is computed with this geoid */
    private boolean isSelected(GeoidInstaller geoid) {
        final SharedPreferences prefs =
                getSharedPreferences(
                        SolutionOutputSettingsFragment.SHARED_PREFS_NAME, MODE_PRIVATE);
        return !SolutionOutputSettingsFragment.isEllipsoidal(
                        prefs.getString(
                                SolutionOutputSettingsFragment.KEY_HEIGHT,
                                SolutionOutputSettingsFragment.HEIGHT_ELLIPSOIDAL))
                && geoid.model
                        .name()
                        .equals(
                                prefs.getString(
                                        SolutionOutputSettingsFragment.KEY_GEOID_MODEL,
                                        GeoidModel.EMBEDDED.name()));
    }

    private void updateCards() {
        for (GeoidInstaller geoid : GeoidInstaller.values()) {
            final View card = mCards[geoid.ordinal()];
            final TextView state = card.findViewById(R.id.geoid_state);
            final ProgressBar progress = card.findViewById(R.id.geoid_progress);
            final Button button = card.findViewById(R.id.geoid_button);
            final int color, buttonText;
            final String text;

            if (geoid.isRunning()) {
                text =
                        getString(
                                R.string.tools_downloading,
                                geoid.getProgressPercent(),
                                Formatter.formatShortFileSize(this, geoid.downloadSize));
                color = R.color.tools_state_normal;
                buttonText = android.R.string.cancel;
            } else if (geoid.isInstalled()) {
                text =
                        getString(
                                isSelected(geoid)
                                        ? R.string.tools_installed_selected
                                        : R.string.tools_installed,
                                Formatter.formatShortFileSize(this, geoid.getInstalledSize()));
                color = R.color.tools_state_ok;
                buttonText = R.string.tools_delete;
            } else {
                final boolean error = geoid.getErrorResId() != 0;
                text =
                        error
                                ? getString(geoid.getErrorResId())
                                : getString(
                                        R.string.tools_not_installed,
                                        Formatter.formatShortFileSize(this, geoid.downloadSize),
                                        Formatter.formatShortFileSize(
                                                this, geoid.getInstalledSize()));
                color = error ? R.color.tools_state_error : R.color.tools_state_normal;
                buttonText = R.string.tools_install;
            }
            state.setText(text);
            state.setTextColor(getResources().getColor(color));
            progress.setVisibility(geoid.isRunning() ? View.VISIBLE : View.GONE);
            progress.setProgress(geoid.getProgressPercent());
            button.setText(buttonText);
        }
    }
}
