package gpsplus.rtkgps;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.DialogInterface;
import android.content.pm.PackageManager.NameNotFoundException;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.MenuItem;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import gpsplus.rtkgps.utils.ChangeLog;
import gpsplus.rtkgps.utils.Translated;
import java.util.Locale;

public class AboutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (NameNotFoundException nnfe) {
            nnfe.printStackTrace();
        }
        ((TextView) findViewById(R.id.version)).setText(getString(R.string.about_version, version));
        ((TextView) findViewById(R.id.rtklib_version))
                .setText(getString(R.string.about_rtklib_version, BuildConfig.RTKLIB_VERSION));
        setHtml(findViewById(R.id.about_authors), R.string.about_authors_list);

        if (Translated.contains(Locale.getDefault().getISO3Language())) {
            findViewById(R.id.translation_card).setVisibility(View.GONE);
        } else {
            ((TextView) findViewById(R.id.translation_label))
                    .setText(
                            getString(
                                            R.string.about_translation_title,
                                            Locale.getDefault().getDisplayLanguage(Locale.ENGLISH))
                                    + "\n"
                                    + getString(R.string.about_translation_subtitle)
                                    + "\n"
                                    + getString(R.string.about_translation_message).trim());
            setHtml(findViewById(R.id.translation_link), R.string.about_translation_link);
        }
    }

    private void setHtml(TextView view, int resId) {
        view.setText(Html.fromHtml(getString(resId)));
        view.setMovementMethod(LinkMovementMethod.getInstance());
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public void onLicensesButtonClicked(View v) {
        new OpenSourceLicensesDialog().show(getFragmentManager(), null);
    }

    public void onChangelogButtonClicked(View v) {
        new ChangeLog(this).getFullLogDialog().show();
    }

    public static class OpenSourceLicensesDialog extends DialogFragment {
        @Override
        public Dialog onCreateDialog(Bundle savedInstanceState) {
            WebView webView = new WebView(getActivity());
            webView.setBackgroundColor(Color.TRANSPARENT);
            webView.loadUrl("file:///android_asset/licenses.html");

            return new AlertDialog.Builder(getActivity())
                    .setTitle(R.string.about_licenses)
                    .setView(webView)
                    .setPositiveButton(
                            android.R.string.ok,
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int whichButton) {
                                    dialog.dismiss();
                                }
                            })
                    .create();
        }
    }
}
