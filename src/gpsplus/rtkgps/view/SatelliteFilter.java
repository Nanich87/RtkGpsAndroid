package gpsplus.rtkgps.view;

import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkServerObservationStatus.SatStatus;

/** Constellation shown on the satellite views */
public enum SatelliteFilter {
    ALL(R.id.sat_filter_all, '\0', 0),
    GPS(R.id.sat_filter_gps, 'G', R.drawable.flag_gps),
    GLONASS(R.id.sat_filter_glo, 'R', R.drawable.flag_glonass),
    GALILEO(R.id.sat_filter_gal, 'E', R.drawable.flag_galileo),
    BEIDOU(R.id.sat_filter_cmp, 'C', R.drawable.flag_beidou),
    ;

    private final int mButtonId;
    private final char mSatIdPrefix;
    private final int mFlagId;

    private SatelliteFilter(int buttonId, char satIdPrefix, int flagId) {
        mButtonId = buttonId;
        mSatIdPrefix = satIdPrefix;
        mFlagId = flagId;
    }

    public int getButtonId() {
        return mButtonId;
    }

    /** @return drawable of the flag, 0 if there is none */
    int getFlagId() {
        return mFlagId;
    }

    /** @return the system of the satellite, {@link #ALL} for a system without filter */
    static SatelliteFilter valueOfSatellite(String satId) {
        if (satId == null || satId.isEmpty()) return ALL;
        for (SatelliteFilter f : values()) {
            if (f != ALL && f.mSatIdPrefix == satId.charAt(0)) return f;
        }
        return ALL;
    }

    public static SatelliteFilter valueOfButton(int buttonId) {
        for (SatelliteFilter f : values()) {
            if (f.mButtonId == buttonId) return f;
        }
        return ALL;
    }

    public boolean accepts(SatStatus status) {
        return this == ALL || valueOfSatellite(status.getSatId()) == this;
    }
}
