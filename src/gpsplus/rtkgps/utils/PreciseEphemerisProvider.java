package gpsplus.rtkgps.utils;

import gpsplus.rtkgps.MainActivity;
import gpsplus.rtklib.RtkCommon;
import java.io.File;

/** File with precise orbits in the storage directory, loaded when the server starts */
public enum PreciseEphemerisProvider {
    IGU_NASA("igu%W%D_%hb.sp3"),
    IGU_IGN("igu%W%D_%hb.sp3"),
    ESU_ESA("esu%W%D_%hb.sp3");

    private final String mFileTemplate;

    PreciseEphemerisProvider(String fileTemplate) {
        mFileTemplate = fileTemplate;
    }

    public File getCurrentOrbitFile() {
        return new File(
                MainActivity.getFileStorageDirectory(),
                RtkCommon.reppath(
                        mFileTemplate, System.currentTimeMillis() / 1000 - 3600 * 6, "", ""));
    }
}
