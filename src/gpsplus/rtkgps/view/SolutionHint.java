package gpsplus.rtkgps.view;

import android.content.res.Resources;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.ProcessingOptions;
import gpsplus.rtklib.RtkControlResult;
import gpsplus.rtklib.RtkServer;
import gpsplus.rtklib.RtkServerObservationStatus;
import gpsplus.rtklib.RtkServerSettings;
import gpsplus.rtklib.RtkServerStreamStatus;
import gpsplus.rtklib.Solution;
import gpsplus.rtklib.constants.SolutionStatus;
import gpsplus.rtklib.constants.StreamType;
import java.util.Locale;

/** Explains in one sentence what is missing for a better solution */
public final class SolutionHint {

    /** Fewest satellites for a position */
    private static final int MIN_SATELLITES = 4;

    /** RTKLIB nmeareq: send the current single solution to the base */
    private static final int NMEA_REQUEST_SINGLE = 2;

    private static final String[] SYSTEM_NAMES = {"GPS", "GLONASS", "Galileo", "BeiDou"};

    private SolutionHint() {}

    /**
     * @param ephemerides see {@link RtkServer#getEphemerisStatus(int[])}
     * @return text to show, empty if nothing is missing
     */
    public static String get(
            Resources res,
            int serverStatus,
            RtkServerStreamStatus streams,
            RtkServerSettings settings,
            RtkServerObservationStatus rover,
            RtkServerObservationStatus base,
            int[] ephemerides,
            RtkControlResult result) {

        if (settings == null || serverStatus == RtkServerStreamStatus.STATE_CLOSE)
            return res.getString(R.string.hint_server_off);
        if (serverStatus == RtkServerStreamStatus.STATE_ERROR)
            return res.getString(R.string.hint_server_error);
        if (streams.getInputRoverStatus() < RtkServerStreamStatus.STATE_CONNECT)
            return res.getString(R.string.hint_rover_not_connected);
        if (rover.getNumSatellites() == 0 || result.isOutdated())
            return res.getString(R.string.hint_rover_no_data);

        final Solution sol = result.getSolution();
        final SolutionStatus status = sol.getSolutionStatus();
        final ProcessingOptions options = settings.getProcessingOptions();

        if (status == SolutionStatus.FIX) return "";

        if (status == SolutionStatus.FLOAT) {
            // RTKLIB reports ratio 0 while it does not try to fix the ambiguities
            if (sol.getRatio() <= 0.0) return res.getString(R.string.hint_float_converging);
            return res.getString(
                    R.string.hint_float_ratio,
                    String.format(Locale.US, "%.1f", sol.getRatio()),
                    String.format(Locale.US, "%.1f", options.getValidThresoldAR()));
        }

        int observed = 0, usable = 0;
        for (int i = 0; i < SYSTEM_NAMES.length; ++i) {
            observed += ephemerides[2 * i];
            usable += ephemerides[2 * i + 1];
        }

        if (status == SolutionStatus.NONE) {
            if (observed < MIN_SATELLITES)
                return res.getString(R.string.hint_few_satellites, observed);
            if (usable < MIN_SATELLITES)
                return res.getString(R.string.hint_no_ephemerides, formatEphemerides(ephemerides));
        }

        if (options.getPositioningMode().isRelative()) {
            final String baseHint = getBaseHint(res, streams, settings, rover, base, status);
            if (baseHint != null) return baseHint;
            return res.getString(
                    R.string.hint_few_common_satellites, formatEphemerides(ephemerides));
        }

        return status == SolutionStatus.NONE ? res.getString(R.string.hint_no_solution) : "";
    }

    private static String getBaseHint(
            Resources res,
            RtkServerStreamStatus streams,
            RtkServerSettings settings,
            RtkServerObservationStatus rover,
            RtkServerObservationStatus base,
            SolutionStatus status) {
        if (settings.getInputBase().getType() == StreamType.NONE)
            return res.getString(R.string.hint_base_not_configured);
        if (streams.getInputBaseStatus() < RtkServerStreamStatus.STATE_CONNECT)
            return res.getString(R.string.hint_base_not_connected);
        if (base.getNumSatellites() == 0) {
            if (status == SolutionStatus.NONE
                    && settings.getNmeaRequestType() == NMEA_REQUEST_SINGLE)
                return res.getString(R.string.hint_base_waits_position);
            return res.getString(R.string.hint_base_no_data);
        }
        final long ageMs = rover.getTime().getGpsTimeMillis() - base.getTime().getGpsTimeMillis();
        if (ageMs > 1000 * settings.getProcessingOptions().getMaxAge())
            return res.getString(R.string.hint_base_stale, ageMs / 1000);
        return null;
    }

    /** For example "GPS 2/9, GLONASS 0/8" */
    private static String formatEphemerides(int[] ephemerides) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < SYSTEM_NAMES.length; ++i) {
            if (ephemerides[2 * i] == 0) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(SYSTEM_NAMES[i])
                    .append(' ')
                    .append(ephemerides[2 * i + 1])
                    .append('/')
                    .append(ephemerides[2 * i]);
        }
        return sb.toString();
    }
}
