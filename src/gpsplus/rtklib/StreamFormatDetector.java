package gpsplus.rtklib;

import gpsplus.rtklib.constants.StreamFormat;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * Recognizes the format of the data of a receiver. Only messages with a correct
 * checksum count, so random data are not taken for a format.
 */
public final class StreamFormatDetector {

    /** At least one second of data at the usual rates */
    private static final int BUFFER_SIZE = 16384;

    /** Two messages, a short checksum can match by chance */
    private static final int MIN_MESSAGES = 2;

    private static final int MAX_NMEA_LENGTH = 120;

    private byte[] mData = new byte[0];

    private long mLastDataTime;

    /**
     * Adds received data, only the last ones are kept.
     * @param time monotonic time, ms
     */
    public void add(byte[] data, long time) {
        if (data.length == 0 && mLastDataTime != 0) return;
        mLastDataTime = time;
        final int added = Math.min(data.length, BUFFER_SIZE);
        final int kept = Math.min(mData.length, BUFFER_SIZE - added);
        final byte[] joined = Arrays.copyOfRange(mData, mData.length - kept, mData.length + added);
        System.arraycopy(data, data.length - added, joined, kept, added);
        mData = joined;
    }

    public void reset() {
        mData = new byte[0];
        mLastDataTime = 0;
    }

    /** @return true if no data came for this time, ms */
    public boolean isSilent(long time, long timeout) {
        return mLastDataTime != 0 && time - mLastDataTime > timeout;
    }

    /** RTCM 3, u-blox, Unicore, NovAtel, Septentrio and NMEA are recognized */
    public Set<StreamFormat> getFormats() {
        final int[] counts = new int[StreamFormat.values().length];
        int i = 0;
        while (i < mData.length) {
            StreamFormat format = null;
            int length = 0;
            switch (u1(i)) {
                case 0xD3:
                    format = StreamFormat.RTCM3;
                    length = getRtcm3Length(i);
                    break;
                case 0xB5:
                    format = StreamFormat.UBX;
                    length = getUbxLength(i);
                    break;
                case 0xAA:
                    if (u1(i + 1) != 0x44) break;
                    if (u1(i + 2) == 0xB5) {
                        format = StreamFormat.UNICORE;
                        length = checkCrc32(i, 24 + u2(i + 6) + 4);
                    } else if (u1(i + 2) == 0x12) {
                        format = StreamFormat.OEM4;
                        length = checkCrc32(i, u1(i + 3) + u2(i + 8) + 4);
                    }
                    break;
                case '$':
                    if (u1(i + 1) == '@') {
                        format = StreamFormat.SEPT;
                        length = getSeptentrioLength(i);
                    } else {
                        format = StreamFormat.NMEA;
                        length = getNmeaLength(i);
                    }
                    break;
                default:
                    break;
            }
            if (length > 0) {
                ++counts[format.ordinal()];
                i += length;
            } else {
                ++i;
            }
        }

        final Set<StreamFormat> formats = EnumSet.noneOf(StreamFormat.class);
        for (StreamFormat f : StreamFormat.values()) {
            if (counts[f.ordinal()] >= MIN_MESSAGES) formats.add(f);
        }
        return formats;
    }

    /** Unsigned byte, 0 after the end */
    private int u1(int i) {
        return i < mData.length ? mData[i] & 0xFF : 0;
    }

    /** Little-endian */
    private int u2(int i) {
        return u1(i) | u1(i + 1) << 8;
    }

    // The methods below return the length of the message, or 0 if it is not valid

    private int getRtcm3Length(int i) {
        if ((u1(i + 1) & 0xFC) != 0) return 0;
        final int length = 3 + (u1(i + 1) << 8 | u1(i + 2));
        // Empty messages are only fillers
        if (length < 5 || i + length + 3 > mData.length) return 0;
        int crc = 0;
        for (int k = i; k < i + length; ++k) {
            crc ^= u1(k) << 16;
            for (int bit = 0; bit < 8; ++bit) {
                crc <<= 1;
                if ((crc & 0x1000000) != 0) crc ^= 0x1864CFB;
            }
        }
        final int expected = u1(i + length) << 16 | u1(i + length + 1) << 8 | u1(i + length + 2);
        return crc == expected ? length + 3 : 0;
    }

    private int getUbxLength(int i) {
        if (u1(i + 1) != 0x62) return 0;
        final int length = 6 + u2(i + 4);
        if (i + length + 2 > mData.length) return 0;
        int a = 0, b = 0;
        for (int k = i + 2; k < i + length; ++k) {
            a = (a + u1(k)) & 0xFF;
            b = (b + a) & 0xFF;
        }
        return a == u1(i + length) && b == u1(i + length + 1) ? length + 2 : 0;
    }

    /** CRC of NovAtel and Unicore, in the last 4 bytes */
    private int checkCrc32(int i, int length) {
        if (i + length > mData.length) return 0;
        int crc = 0;
        for (int k = i; k < i + length - 4; ++k) {
            crc ^= u1(k);
            for (int bit = 0; bit < 8; ++bit) {
                crc = (crc & 1) != 0 ? crc >>> 1 ^ 0xEDB88320 : crc >>> 1;
            }
        }
        final int expected = u2(i + length - 4) | u2(i + length - 2) << 16;
        return crc == expected ? length : 0;
    }

    private int getSeptentrioLength(int i) {
        final int length = u2(i + 6);
        if (length < 8 || length % 4 != 0 || i + length > mData.length) return 0;
        int crc = 0;
        for (int k = i + 4; k < i + length; ++k) {
            crc ^= u1(k) << 8;
            for (int bit = 0; bit < 8; ++bit) {
                crc <<= 1;
                if ((crc & 0x10000) != 0) crc ^= 0x11021;
            }
        }
        return crc == u2(i + 2) ? length : 0;
    }

    private int getNmeaLength(int i) {
        int sum = 0;
        for (int k = i + 1; k < i + MAX_NMEA_LENGTH; ++k) {
            final int c = u1(k);
            if (c == '*') {
                final int high = Character.digit(u1(k + 1), 16);
                final int low = Character.digit(u1(k + 2), 16);
                return high >= 0 && low >= 0 && (high << 4 | low) == sum ? k + 3 - i : 0;
            }
            if (c < ' ' || c > '~') return 0;
            sum ^= c;
        }
        return 0;
    }
}
