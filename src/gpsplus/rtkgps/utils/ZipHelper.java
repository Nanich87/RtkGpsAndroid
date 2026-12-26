package gpsplus.rtkgps.utils;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipHelper {
    private static final int BUFFER = 8192;

    /** Far more than the settings need */
    private static final int MAX_FILE_SIZE = 4 << 20;

    private static final int MAX_FILES = 200;

    public static void zip(Map<String, byte[]> files, String zipFileName) throws IOException {
        try (ZipOutputStream out =
                new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zipFileName)))) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                out.putNextEntry(new ZipEntry(file.getKey()));
                out.write(file.getValue());
            }
        }
    }

    /**
     * Reads the whole archive to the memory, which also verifies the checksums.
     * @throws IOException if it is damaged, empty, or has files in folders
     */
    public static Map<String, byte[]> unzip(String zipFileName) throws IOException {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final byte[] buffer = new byte[BUFFER];
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFileName))) {
            ZipEntry ze;
            while ((ze = zis.getNextEntry()) != null) {
                // zip() stores only plain file names
                if (ze.getName().contains("/") || ze.getName().contains("\\")) {
                    throw new IOException("Unexpected path in the archive: " + ze.getName());
                }
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                int len;
                while ((len = zis.read(buffer)) > 0) {
                    out.write(buffer, 0, len);
                    if (out.size() > MAX_FILE_SIZE) throw new IOException("File too large");
                }
                files.put(ze.getName(), out.toByteArray());
                if (files.size() > MAX_FILES) throw new IOException("Too many files");
            }
        }
        if (files.isEmpty()) throw new IOException("No files in the archive");
        return files;
    }
}
