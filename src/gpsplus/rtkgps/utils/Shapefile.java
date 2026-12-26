package gpsplus.rtkgps.utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;

/**
 * Writes points with height in WGS84 to an ESRI Shapefile (.shp, .shx, .dbf, .prj and .cpg).
 *
 * <p>The files are created with the first point and are complete after each point.
 */
public class Shapefile {

    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private static final int FILE_CODE = 9994;
    private static final int VERSION = 1000;
    private static final int SHAPE_POINT_Z = 11;

    private static final int HEADER_SIZE = 100;

    /** Shape type, X, Y and Z, without the optional M */
    private static final int POINT_SIZE = 4 + 3 * 8;

    /** Record number, length and the point */
    private static final int SHP_RECORD_SIZE = 8 + POINT_SIZE;

    private static final int SHX_RECORD_SIZE = 8;

    /** Position of the bounds in the header: min X, min Y, max X, max Y, min Z, max Z */
    private static final int BOUNDS_OFFSET = 36;

    private static final String WGS84 =
            "GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\","
                    + "SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],"
                    + "PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]]";

    /** Columns of the table: name, type, width, decimals */
    private static final Object[][] FIELDS = {
        {"name", 'C', 254, 0},
        {"qN", 'N', 24, 15},
        {"qE", 'N', 24, 15},
        {"qV", 'N', 24, 15},
        {"gps_week", 'N', 18, 0},
        {"gps_tow", 'N', 18, 0},
        {"nSat", 'N', 9, 0},
    };

    private static final int DBF_HEADER_SIZE = 32 + 32 * FIELDS.length + 1;

    private static final byte DBF_END = 0x1a;

    /** Path without extension */
    private final String mPath;

    /** @param baseName name of the files without extension */
    public Shapefile(String directory, String baseName) {
        mPath = directory + File.separator + baseName;
    }

    /**
     * @param qN standard deviation to north, m
     * @param qE standard deviation to east, m
     * @param qV standard deviation of the height, m
     */
    public void addPoint(
            String name,
            double lon,
            double lat,
            double z,
            double qN,
            double qE,
            double qV,
            long gpsWeek,
            long gpsTow,
            int nSat)
            throws IOException {
        final byte[] row = getRow(name, qN, qE, qV, gpsWeek, gpsTow, nSat);

        try (RandomAccessFile shp = new RandomAccessFile(mPath + ".shp", "rw");
                RandomAccessFile shx = new RandomAccessFile(mPath + ".shx", "rw");
                RandomAccessFile dbf = new RandomAccessFile(mPath + ".dbf", "rw")) {
            final int index = (int) (Math.max(0, shp.length() - HEADER_SIZE) / SHP_RECORD_SIZE);
            final double[] bounds = {lon, lat, lon, lat, z, z};
            if (index == 0) {
                writeText(".prj", WGS84);
                writeText(".cpg", "UTF-8");
            } else {
                extendBounds(bounds, readBounds(shp));
            }

            // The .shp is the last one: its length tells how many points are complete
            dbf.seek(DBF_HEADER_SIZE + (long) index * row.length);
            dbf.write(row);
            dbf.write(DBF_END);
            dbf.seek(0);
            dbf.write(getTableHeader(index + 1, row.length));

            final int offset = HEADER_SIZE + index * SHP_RECORD_SIZE;
            shx.seek(HEADER_SIZE + (long) index * SHX_RECORD_SIZE);
            shx.write(
                    ByteBuffer.allocate(SHX_RECORD_SIZE)
                            .putInt(offset / 2)
                            .putInt(POINT_SIZE / 2)
                            .array());
            shx.seek(0);
            shx.write(getHeader(HEADER_SIZE + (index + 1) * SHX_RECORD_SIZE, bounds));

            final ByteBuffer point = ByteBuffer.allocate(SHP_RECORD_SIZE);
            point.putInt(index + 1).putInt(POINT_SIZE / 2);
            point.order(ByteOrder.LITTLE_ENDIAN);
            point.putInt(SHAPE_POINT_Z).putDouble(lon).putDouble(lat).putDouble(z);
            shp.seek(0);
            shp.write(getHeader(offset + SHP_RECORD_SIZE, bounds));
            shp.seek(offset);
            shp.write(point.array());
        }
    }

    /** Header of the .shp and the .shx, the lengths in it are in 16-bit words */
    private static byte[] getHeader(int fileSize, double[] bounds) {
        final ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
        header.putInt(0, FILE_CODE).putInt(24, fileSize / 2);
        header.order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(28, VERSION).putInt(32, SHAPE_POINT_Z);
        for (int i = 0; i < bounds.length; ++i) header.putDouble(BOUNDS_OFFSET + 8 * i, bounds[i]);
        return header.array();
    }

    private static double[] readBounds(RandomAccessFile shp) throws IOException {
        final byte[] header = new byte[HEADER_SIZE];
        shp.seek(0);
        shp.readFully(header);
        final ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        final double[] bounds = new double[6];
        for (int i = 0; i < bounds.length; ++i) {
            bounds[i] = buffer.getDouble(BOUNDS_OFFSET + 8 * i);
        }
        return bounds;
    }

    private static void extendBounds(double[] bounds, double[] other) {
        for (int i = 0; i < bounds.length; ++i) {
            final boolean isMin = i < 2 || i == 4;
            bounds[i] = isMin ? Math.min(bounds[i], other[i]) : Math.max(bounds[i], other[i]);
        }
    }

    private static byte[] getTableHeader(int rows, int rowSize) {
        final Calendar now = Calendar.getInstance();
        final ByteBuffer header =
                ByteBuffer.allocate(DBF_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        header.put((byte) 3);
        header.put((byte) (now.get(Calendar.YEAR) - 1900));
        header.put((byte) (now.get(Calendar.MONTH) + 1));
        header.put((byte) now.get(Calendar.DAY_OF_MONTH));
        header.putInt(rows).putShort((short) DBF_HEADER_SIZE).putShort((short) rowSize);
        for (int i = 0; i < FIELDS.length; ++i) {
            header.position(32 + 32 * i);
            header.put(((String) FIELDS[i][0]).getBytes(UTF_8));
            header.position(32 + 32 * i + 11);
            header.put((byte) ((Character) FIELDS[i][1]).charValue());
            header.position(32 + 32 * i + 16);
            header.put(((Integer) FIELDS[i][2]).byteValue());
            header.put(((Integer) FIELDS[i][3]).byteValue());
        }
        header.put(DBF_HEADER_SIZE - 1, (byte) '\r');
        return header.array();
    }

    /** @param values one for each of {@link #FIELDS} */
    private static byte[] getRow(Object... values) {
        int size = 1;
        for (Object[] field : FIELDS) size += (Integer) field[2];

        // The first space means that the row is not deleted
        final byte[] row = new byte[size];
        Arrays.fill(row, (byte) ' ');
        int start = 1;
        for (int i = 0; i < FIELDS.length; ++i) {
            final int width = (Integer) FIELDS[i][2];
            if (values[i] instanceof String) {
                final byte[] text = ((String) values[i]).getBytes(UTF_8);
                System.arraycopy(text, 0, row, start, getFittingLength(text, width));
            } else {
                final int decimals = (Integer) FIELDS[i][3];
                final String format = values[i] instanceof Double ? "%." + decimals + "f" : "%d";
                final byte[] number = String.format(Locale.ROOT, format, values[i]).getBytes(UTF_8);
                // A number that is too long, or not a number, stays empty
                if (number.length <= width && !isNotFinite(values[i])) {
                    System.arraycopy(number, 0, row, start + width - number.length, number.length);
                }
            }
            start += width;
        }
        return row;
    }

    private static boolean isNotFinite(Object value) {
        return value instanceof Double
                && (((Double) value).isNaN() || ((Double) value).isInfinite());
    }

    /** Does not cut a character of several bytes */
    private static int getFittingLength(byte[] text, int width) {
        if (text.length <= width) return text.length;
        int length = width;
        while (length > 0 && (text[length] & 0xc0) == 0x80) --length;
        return length;
    }

    private void writeText(String extension, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(mPath + extension)) {
            out.write(text.getBytes(UTF_8));
        }
    }
}
