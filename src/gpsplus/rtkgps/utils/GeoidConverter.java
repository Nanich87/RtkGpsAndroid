package gpsplus.rtkgps.utils;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Converts a geoid grid of GeographicLib (16 bit PGM) to the format of the
 * original NGA file with the same grid, which is what RTKLIB reads.
 */
public class GeoidConverter {

    public enum Format {
        /** WW15MGH.DAC: big-endian 16 bit integers, cm */
        EGM96_M150(1440, 721, 2),
        /** Und_min2.5x2.5: little-endian floats, m, an empty field around each row */
        EGM2008_M25(8640, 4321, 4);
        final int columns, rows, bytes;

        Format(int columns, int rows, int bytes) {
            this.columns = columns;
            this.rows = rows;
            this.bytes = bytes;
        }

        public long getFileSize() {
            return (long) rows * (columns + (bytes == 4 ? 2 : 0)) * bytes;
        }
    }

    private GeoidConverter() {}

    public static void convert(InputStream pgm, OutputStream out, Format format)
            throws IOException {
        double offset = Double.NaN, scale = Double.NaN;

        if (!"P5".equals(readLine(pgm))) throw new IOException("Not a PGM file");
        String line;
        while ((line = readLine(pgm)).startsWith("#")) {
            final String[] words = line.substring(1).trim().split("\\s+");
            if (words.length == 2 && words[0].equals("Offset"))
                offset = Double.parseDouble(words[1]);
            if (words.length == 2 && words[0].equals("Scale")) scale = Double.parseDouble(words[1]);
        }
        final String[] size = line.trim().split("\\s+");
        if (size.length != 2
                || Integer.parseInt(size[0]) != format.columns
                || Integer.parseInt(size[1]) != format.rows
                || !"65535".equals(readLine(pgm).trim())
                || Double.isNaN(offset)
                || Double.isNaN(scale)) {
            throw new IOException("Unexpected geoid grid");
        }

        final DataInputStream in = new DataInputStream(pgm);
        final byte[] src = new byte[format.columns * 2];
        final byte[] dst = new byte[(int) (format.getFileSize() / format.rows)];
        for (int row = 0; row < format.rows; ++row) {
            in.readFully(src);
            for (int i = 0; i < format.columns; ++i) {
                final int raw = (src[2 * i] & 0xff) << 8 | (src[2 * i + 1] & 0xff);
                final double height = offset + scale * raw;
                if (format.bytes == 2) {
                    final int cm = (int) Math.round(height * 100);
                    dst[2 * i] = (byte) (cm >> 8);
                    dst[2 * i + 1] = (byte) cm;
                } else {
                    final int bits = Float.floatToIntBits((float) height);
                    for (int b = 0; b < 4; ++b) dst[4 * (i + 1) + b] = (byte) (bits >> 8 * b);
                }
            }
            out.write(dst);
        }
    }

    private static String readLine(InputStream in) throws IOException {
        final StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != '\n') {
            if (c < 0 || sb.length() > 1000) throw new IOException("Wrong PGM header");
            sb.append((char) c);
        }
        return sb.toString();
    }
}
