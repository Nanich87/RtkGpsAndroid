package gpsplus.rtklib.constants;

public class Constants {

    /** number of carrier frequencies */
    public static final int NFREQ = 3;

    /** min satellite PRN number of GPS */
    public static final int MINPRNGPS = 1;

    /** max satellite PRN number of GPS */
    public static final int MAXPRNGPS = 32;

    /** number of GPS satellites */
    public static final int NSATGPS = MAXPRNGPS - MINPRNGPS + 1;

    /** min satellite slot number of GLONASS */
    public static final int MINPRNGLO = 1;

    /** max satellite slot number of GLONASS */
    public static final int MAXPRNGLO = 27;

    /** number of GLONASS satellites */
    public static final int NSATGLO = MAXPRNGLO - MINPRNGLO + 1;

    /** min satellite PRN number of Galileo */
    public static final int MINPRNGAL = 1;

    /** max satellite PRN number of Galileo */
    public static final int MAXPRNGAL = 36;

    /** number of Galileo satellites */
    public static final int NSATGAL = MAXPRNGAL - MINPRNGAL + 1;

    /** min satellite PRN number of QZSS */
    public static final int MINPRNQZS = 193;

    /** max satellite PRN number of QZSS */
    public static final int MAXPRNQZS = 202;

    /** min satellite PRN number of QZSS SAIF */
    public static final int MINPRNQZS_S = 183;

    /** max satellite PRN number of QZSS SAIF */
    public static final int MAXPRNQZS_S = 191;

    /** number of QZSS satellites */
    public static final int NSATQZS = MAXPRNQZS - MINPRNQZS + 1;

    /** min satellite sat number of BeiDou */
    public static final int MINPRNCMP = 1;

    /** max satellite sat number of BeiDou */
    public static final int MAXPRNCMP = 50;

    /** number of Compass satellites */
    public static final int NSATCMP = MAXPRNCMP - MINPRNCMP + 1;

    /** min satellite PRN number of SBAS */
    public static final int MINPRNSBS = 120;

    /** max satellite PRN number of SBAS */
    public static final int MAXPRNSBS = 158;

    /** number of SBAS satellites */
    public static final int NSATSBS = MAXPRNSBS - MINPRNSBS + 1;

    public static final int MAXSAT = NSATGPS + NSATGLO + NSATGAL + NSATQZS + NSATCMP + NSATSBS;

    /** max number of solution buffer */
    public static final int MAXSOLBUF = 256;
}
