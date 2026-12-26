package gpsplus.rtkgps.utils;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;

/** The permissions depend on the version of Android */
public final class Permissions {

    private Permissions() {}

    public static boolean isGranted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** @return the permissions to request, empty if all are granted */
    public static List<String> getMissing(Context ctx) {
        final List<String> missing = new ArrayList<>();
        if (!isGranted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)) {
            // Since Android 12 the precise location can be requested only with the other one
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                && !isGranted(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE))
            missing.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        if (!canUseBluetooth(ctx)) missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !isGranted(ctx, Manifest.permission.POST_NOTIFICATIONS))
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        return missing;
    }

    public static boolean canUseBluetooth(Context ctx) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || isGranted(ctx, Manifest.permission.BLUETOOTH_CONNECT);
    }

    /** Since Android 11 the RtkGps folder needs a permission that is given in the settings */
    public static boolean needsAllFilesAccess() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && !Environment.isExternalStorageManager();
    }

    /** Opens the page of the settings with the switch for all files */
    public static void openAllFilesAccess(Activity activity, int requestCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        try {
            activity.startActivityForResult(
                    new Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + activity.getPackageName())),
                    requestCode);
        } catch (ActivityNotFoundException e) {
            activity.startActivityForResult(
                    new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), requestCode);
        }
    }
}
