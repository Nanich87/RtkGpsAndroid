/* Android additions to RTKLIB and checks of the ids shared with the Java code */
#ifndef RTKLIB_ANDROID_H
#define RTKLIB_ANDROID_H

#include "rtklib.h"

/* unix domain socket server: Bluetooth, USB and MobileMapper receivers.
 * The id is outside of the range used by RTKLIB itself. */
#define STR_UNIXSVR 100

/* The Java enums in gpsplus.rtklib.constants repeat these numbers. RTKLIB
 * renumbers them between versions, so fail the build instead of silently
 * selecting a wrong stream type or decoder. */
#define CHECK_ID(name, id) _Static_assert((name) == (id), #name " changed, update the Java enum")

/* StreamType.java */
CHECK_ID(STR_NONE, 0);
CHECK_ID(STR_SERIAL, 1);
CHECK_ID(STR_FILE, 2);
CHECK_ID(STR_TCPSVR, 3);
CHECK_ID(STR_TCPCLI, 4);
CHECK_ID(STR_NTRIPSVR, 5);
CHECK_ID(STR_NTRIPCLI, 6);
CHECK_ID(STR_FTP, 7);
CHECK_ID(STR_HTTP, 8);
CHECK_ID(STR_UDPSVR, 10);
CHECK_ID(STR_UDPCLI, 11);

/* StreamFormat.java */
CHECK_ID(STRFMT_RTCM2, 0);
CHECK_ID(STRFMT_RTCM3, 1);
CHECK_ID(STRFMT_OEM4, 2);
CHECK_ID(STRFMT_UBX, 4);
CHECK_ID(STRFMT_CRES, 6);
CHECK_ID(STRFMT_STQ, 7);
CHECK_ID(STRFMT_JAVAD, 8);
CHECK_ID(STRFMT_NVS, 9);
CHECK_ID(STRFMT_BINEX, 10);
CHECK_ID(STRFMT_RT17, 11);
CHECK_ID(STRFMT_SEPT, 12);
CHECK_ID(STRFMT_UNICORE, 14);
CHECK_ID(STRFMT_RINEX, 15);
CHECK_ID(STRFMT_SP3, 16);
CHECK_ID(STRFMT_RNXCLK, 17);
CHECK_ID(STRFMT_SBAS, 18);
CHECK_ID(STRFMT_NMEA, 19);

/* StationPositionType.java */
CHECK_ID(POSOPT_SINGLE, 2);
CHECK_ID(POSOPT_FILE, 3);
CHECK_ID(POSOPT_RINEX, 4);
CHECK_ID(POSOPT_RTCM, 5);

/* SolutionFormat.java */
CHECK_ID(SOLF_NMEA, 3);
CHECK_ID(SOLF_GSIF, 5);

#endif
