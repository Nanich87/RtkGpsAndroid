# RTKGPS+

Precise positioning on Android with [RTKLIB-EX][rtklib-ex] 2.5.1. Connect a GNSS
receiver over Bluetooth or USB, add a base station over NTRIP and get a position
with centimeter accuracy.

This is a port of rtknavi from RTKLIB, based on [RtkGps][illarionov] by Alexey
Illarionov and [RtkGps+][rtkgpsplus] by Ronan Le Meillat and contributors.

| Status | Sky plot | Map |
|:---:|:---:|:---:|
| <img src="docs/screenshots/status.png" width="200" alt="Status screen with a fixed solution"> | <img src="docs/screenshots/skyplot.png" width="200" alt="Sky plot"> | <img src="docs/screenshots/map.png" width="200" alt="Map"> |
| **Menu** | **Input streams** | **Receiver** |
| <img src="docs/screenshots/menu.png" width="200" alt="Menu"> | <img src="docs/screenshots/input-streams.png" width="200" alt="Input streams"> | <img src="docs/screenshots/receiver.png" width="200" alt="Receiver settings"> |
| **Output streams** | **Tools** | **About** |
| <img src="docs/screenshots/output-streams.png" width="200" alt="Output streams"> | <img src="docs/screenshots/tools.png" width="200" alt="Geoid models"> | <img src="docs/screenshots/about.png" width="200" alt="About"> |

Coordinates, addresses and device names are covered in the screenshots.

## What is new in 1.1

- RTKLIB-EX 2.5.1
- Vector map with [MapLibre Native][maplibre], OpenFreeMap or OpenStreetMap
- Large solution status, a hint about what is missing for a fix, satellites
  filtered by constellation
- New screens for the input, output and log streams, with the live state of each
- Commands for u-blox C099-F9P over Bluetooth with GPS, GLONASS and Galileo
- USB receivers work on recent Android versions and reconnect after the cable is
  removed, with a new driver for FTDI chips
- Icons in the menus and flags for the constellations
- Bulgarian translation, and completed French, Spanish, Polish, German and Chinese
- Passwords are not written to the settings file or to the Android backup
- Corrected horizontal accuracy (HRMS)
- The GPX trace is saved again
- Targets Android 14, 64-bit ARM

## Features

- Single, DGPS/DGNSS, kinematic, static, moving-base, fixed and PPP positioning
- GPS, GLONASS, Galileo, BeiDou, QZSS and SBAS
- Input over Bluetooth, USB (ACM, PL2303, FTDI), TCP, UDP, NTRIP or
  from a file
- RTCM 2 and 3, u-blox, NovAtel, Hemisphere, SkyTraq, Javad, NVS, BINEX,
  Septentrio, Unicore and Trimble RT17
- Positions to a file, TCP or NTRIP as latitude/longitude, ECEF, baseline or NMEA
- Raw data logs for post-processing and a GPX trace
- UTM, French projections and any PROJ.4 definition
- Height above sea level with a choice of geoid models
- Mock locations for other applications

## Requirements

- Android 6.0 or newer, `arm64-v8a`. The debug build is also for `x86` and `x86_64` (emulator)
- A GNSS receiver that sends raw measurements in one of the formats above
- For RTK: a base station or an NTRIP service, and internet

## Getting started

This example is for a u-blox C099-F9P, which was used for testing.

1. Pair the receiver in the Android Bluetooth settings.
2. **Input streams → Receiver**: connection type *Bluetooth*, choose the device,
   data format *u-blox (UBX)*.
3. **Commands to the receiver**: *C099-F9P Bluetooth: GPS + GLONASS + Galileo*.
   The commands are stored only in the RAM of the receiver. All constellations
   together may overload its Bluetooth link.
4. **Input streams → Base station**: connection type *NTRIP client*, enter the
   host, port, mountpoint, user and password from your service, data format
   *RTCM 3*. If the service chooses the nearest station, set *Position sent to
   the base* to *Current position*.
5. **Processing options**: positioning mode *Kinematic*, or *Static* if the
   antenna does not move, and only the navigation systems that both the receiver
   and the base send.
6. Turn on **Server** in the side menu. The status goes from *Single* to *Float*
   and then *Fixed*. If it does not, the hint below the coordinates tells what is
   missing.

### Unicore UM982 over USB

Tested on a board with an FTDI chip that was already set to send RTCM 3.

1. Connect it with an OTG cable.
2. **Input streams → Receiver**: connection type *USB*, baud rate *115200*, data
   format *RTCM 3*. Choose *Unicore* only if the receiver sends binary messages
   like OBSVMB.
3. No commands are needed if the receiver sends MSM7 measurements (1077, 1087,
   1097, 1127) and ephemerides (1019, 1020, 1042, 1045, 1046) every second.
   Otherwise configure it first with the software from Unicore.
4. Turn on **Server** and allow the access to the USB device.
5. **Processing options**: *L1 + L2 + L5* if the base sends L5 too.

If the receiver sends another format than the selected one, the hint on the
status screen tells which.

Changes of the streams apply after a restart of the server, a bar with a
**Restart** button appears when it is needed.

## Files

Logs, solutions and geoid models are in the `RtkGps` folder of the shared storage.
The GPX trace is written to the folder of the session when the server stops.
File names may contain `%Y %m %d %h %M %S` for the date and time.

## Geoid models

A coarse EGM96 model (1°x1°) is built in. **Tools** downloads EGM96 15' and
EGM2008 2.5'. Then select the height type and the model in **Solution options**.

Other models supported by RTKLIB can be copied to the `RtkGps` folder by hand
under these names: `EGM2008_M10.geoid`, `GSI2000_M15.geoid`. If the file is
missing, the built-in model or the ellipsoidal height is used.

## NTRIP caster

The built-in NTRIP Caster 0.1.5 is experimental and may not stop cleanly without
closing the application. Its configuration is in `RtkGps/ntripcaster`. Change the
default passwords before you use it on a shared network.

## Building

You need JDK 17, the Android SDK (platform 35, build tools 35.0.1) and an NDK.

```
git clone --recurse-submodules https://github.com/Nanich87/RtkGpsAndroid.git
cd RtkGpsAndroid
export ANDROID_NDK_HOME=/path/to/ndk
./gradlew assembleDebug
```

It was built on Linux with NDK 30. The APK is in `build/outputs/apk/debug`.

A tag like `v1.1` starts the GitHub workflow *Release*, which builds the signed APK
and adds it to a draft release. The tag has to match `versionName` in `build.gradle`.
The signing key is in the secrets `RTKGPS_KEYSTORE_BASE64`, `RTKGPS_KEYSTORE_PASSWORD`,
`RTKGPS_KEY_ALIAS` and `RTKGPS_KEY_PASSWORD` of the repository.

The Java code in `src/gpsplus` is formatted with google-java-format (AOSP style).
Run `./gradlew spotlessApply` before a commit.

## Translations

The interface is in English, Bulgarian, French, Spanish, Polish, German and
Chinese. Corrections by native speakers are welcome.

## License

The original code is under the terms in [LICENSE.txt](LICENSE.txt). The licenses
of the libraries are listed in the application under **About → Licenses**.

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.

[rtklib-ex]: https://github.com/rtklibexplorer/RTKLIB
[illarionov]: https://github.com/illarionov/RtkGps
[rtkgpsplus]: https://github.com/eltorio/RtkGps
[maplibre]: https://maplibre.org/
