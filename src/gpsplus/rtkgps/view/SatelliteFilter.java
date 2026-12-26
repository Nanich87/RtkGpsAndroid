package gpsplus.rtkgps.view;

import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkServerObservationStatus.SatStatus;

/** Constellation shown on the satellite views */
public enum SatelliteFilter {

    ALL(R.id.sat_filter_all, '\0'),
    GPS(R.id.sat_filter_gps, 'G'),
    GLONASS(R.id.sat_filter_glo, 'R'),
    GALILEO(R.id.sat_filter_gal, 'E'),
    BEIDOU(R.id.sat_filter_cmp, 'C'),
    ;

    private final int mButtonId;
    private final char mSatIdPrefix;

    private SatelliteFilter(int buttonId, char satIdPrefix) {
        mButtonId = buttonId;
        mSatIdPrefix = satIdPrefix;
    }

    public int getButtonId() {
        return mButtonId;
    }

    public static SatelliteFilter valueOfButton(int buttonId) {
        for (SatelliteFilter f: values()) {
            if (f.mButtonId == buttonId) return f;
        }
        return ALL;
    }

    public boolean accepts(SatStatus status) {
        if (this == ALL) return true;
        final String id = status.getSatId();
        return id != null && !id.isEmpty() && id.charAt(0) == mSatIdPrefix;
    }
}
