package gpsplus.rtkgps.usb;

import android.content.Context;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** FTDI chips: FT232R, FT230X, FT232H and the first port of FT2232 and FT4232 */
public class UsbFTDIController extends UsbSerialController {

    private static final String TAG = UsbFTDIController.class.getSimpleName();

    private static final int VENDOR_ID = 0x0403;

    private static final int REQUEST_TYPE = UsbConstants.USB_DIR_OUT | UsbConstants.USB_TYPE_VENDOR;
    private static final int REQUEST_RESET = 0;
    private static final int REQUEST_SET_FLOW_CONTROL = 2;
    private static final int REQUEST_SET_BAUDRATE = 3;
    private static final int REQUEST_SET_DATA = 4;

    private static final int CONTROL_TIMEOUT_MS = 1000;

    /** Number of the first port in the requests */
    private static final int PORT = 1;

    private final UsbInterface mUsbInterface;
    private final UsbEndpoint mBulkInEndpoint;
    private final UsbEndpoint mBulkOutEndpoint;
    private final SerialLineConfiguration mSerialLineConfiguration = new SerialLineConfiguration();

    private UsbDeviceConnection mUsbConnection;
    private InputStream mInputStream;
    private OutputStream mOutputStream;

    public UsbFTDIController(UsbManager usbManager, UsbDevice usbDevice, Context context)
            throws UsbControllerException {
        super(usbManager, usbDevice, context);

        if (!probe(usbDevice) || usbDevice.getInterfaceCount() < 1) {
            throw new UsbControllerException("Not an FTDI device");
        }

        mUsbInterface = usbDevice.getInterface(0);
        UsbEndpoint in = null, out = null;
        for (int i = 0; i < mUsbInterface.getEndpointCount(); ++i) {
            final UsbEndpoint e = mUsbInterface.getEndpoint(i);
            if (e.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
            if (e.getDirection() == UsbConstants.USB_DIR_IN) in = e;
            else out = e;
        }
        if (in == null || out == null) {
            throw new UsbControllerException("Bulk endpoints not found");
        }
        mBulkInEndpoint = in;
        mBulkOutEndpoint = out;
    }

    private static boolean probe(UsbDevice d) {
        final int vid = d.getVendorId(), pid = d.getProductId();
        /* Keep in sync usb_device_filter.xml */
        return vid == VENDOR_ID
                || (vid == 0x045e && pid == 0x02b0)
                || (vid == 0x0584 && pid == 0xb020); /* REX-USB60F */
    }

    @Override
    public synchronized void attach() throws UsbControllerException {
        if (mUsbConnection != null) return;

        if (!mUsbManager.hasPermission(mUsbDevice)) {
            throw new UsbControllerException("no permission");
        }
        mUsbConnection = mUsbManager.openDevice(mUsbDevice);
        if (mUsbConnection == null) throw new UsbControllerException("openDevice() failed");

        if (!mUsbConnection.claimInterface(mUsbInterface, true)) {
            detach();
            throw new UsbControllerException("claimInterface() failed");
        }
        if (!request(REQUEST_RESET, 0, PORT)
                || !request(REQUEST_SET_FLOW_CONTROL, 0, PORT)
                || !applySerialLineConfiguration()) {
            detach();
            throw new UsbControllerException("FTDI setup failed");
        }

        mInputStream = new FtdiInputStream(mUsbConnection, mBulkInEndpoint);
        mOutputStream = new UsbSerialOutputStream(mUsbConnection, mBulkOutEndpoint);
    }

    @Override
    public synchronized void detach() {
        if (mUsbConnection == null) return;
        mUsbConnection.releaseInterface(mUsbInterface);
        mUsbConnection.close();
        mUsbConnection = null;
        mInputStream = null;
        mOutputStream = null;
    }

    @Override
    public synchronized void setSerialLineConfiguration(SerialLineConfiguration config) {
        mSerialLineConfiguration.set(config);
        if (mUsbConnection != null && !applySerialLineConfiguration()) {
            Log.e(TAG, "Serial line configuration not set");
        }
    }

    @Override
    public synchronized SerialLineConfiguration getSerialLineConfiguration() {
        return new SerialLineConfiguration(mSerialLineConfiguration);
    }

    @Override
    public synchronized InputStream getInputStream() {
        return mInputStream;
    }

    @Override
    public synchronized OutputStream getOutputStream() {
        return mOutputStream;
    }

    private boolean request(int request, int value, int index) {
        return mUsbConnection.controlTransfer(
                        REQUEST_TYPE, request, value, index, null, 0, CONTROL_TIMEOUT_MS)
                >= 0;
    }

    private boolean applySerialLineConfiguration() {
        final int divisor = getBaudrateDivisor(mSerialLineConfiguration.getBaudrate());
        int index = divisor >> 16;
        if (hasPortInBaudrate()) index = index << 8 | PORT;
        return request(REQUEST_SET_BAUDRATE, divisor & 0xffff, index)
                && request(REQUEST_SET_DATA, getDataValue(mSerialLineConfiguration), PORT);
    }

    /** FT2232, FT4232 and FT232H expect the port next to the high bits of the divisor */
    private boolean hasPortInBaudrate() {
        if (mUsbDevice.getInterfaceCount() > 1) return true;
        return mUsbDevice.getVersion().startsWith("9."); // FT232H
    }

    /**
     * The clock is 3 MHz, the divisor has steps of 1/8.
     *
     * @return the value of the request in the low 16 bits and its index above them
     */
    static int getBaudrateDivisor(int baudrate) {
        if (baudrate >= 2500000) return 0; // 3 Mbaud
        if (baudrate >= 1750000) return 1; // 2 Mbaud
        final int eighths = Math.min((24000000 + baudrate / 2) / baudrate, 0x1ffff);
        // Codes of 0/8, 1/8 ... 7/8
        final int[] fractions = {0, 3, 2, 4, 1, 5, 6, 7};
        return eighths >> 3 | fractions[eighths & 7] << 14;
    }

    static int getDataValue(SerialLineConfiguration config) {
        // Only 7 and 8 bits are supported. The codes of the parity and of the
        // stop bits are the same as in USB CDC
        return (config.getDataBits() == 7 ? 7 : 8)
                | config.getParity().getPstnCode() << 8
                | config.getStopBits().getPstnCode() << 11;
    }

    /** Removes the two bytes with the state of the lines from the start of each packet */
    static int removeStatus(byte[] data, int count, int packetSize) {
        int length = 0;
        for (int start = 0; start < count; start += packetSize) {
            final int size = Math.min(packetSize, count - start) - STATUS_SIZE;
            if (size <= 0) continue;
            System.arraycopy(data, start + STATUS_SIZE, data, length, size);
            length += size;
        }
        return length;
    }

    private static final int STATUS_SIZE = 2;

    private static class FtdiInputStream extends InputStream {

        /** The chip sends the state every 16 ms even without data */
        private static final int READ_TIMEOUT_MS = 2000;

        private static final int BUFFER_SIZE = 4096;

        private final UsbDeviceConnection mConnection;
        private final UsbEndpoint mEndpoint;
        private final byte[] mBuffer;
        private int mPosition, mLength;

        FtdiInputStream(UsbDeviceConnection connection, UsbEndpoint endpoint) {
            mConnection = connection;
            mEndpoint = endpoint;
            // Whole packets, otherwise the transfer fails
            mBuffer =
                    new byte
                            [BUFFER_SIZE
                                    / endpoint.getMaxPacketSize()
                                    * endpoint.getMaxPacketSize()];
        }

        @Override
        public int read() throws IOException {
            final byte[] data = new byte[1];
            int count;
            do {
                count = read(data, 0, 1);
            } while (count == 0);
            return data[0] & 0xff;
        }

        /** @return 0 when there is no data yet */
        @Override
        public synchronized int read(byte[] buffer, int offset, int count) throws IOException {
            if (mPosition == mLength) {
                final int received =
                        mConnection.bulkTransfer(
                                mEndpoint, mBuffer, mBuffer.length, READ_TIMEOUT_MS);
                if (received < 0) throw new IOException("bulkTransfer() error");
                mPosition = 0;
                mLength = removeStatus(mBuffer, received, mEndpoint.getMaxPacketSize());
            }
            final int size = Math.min(count, mLength - mPosition);
            System.arraycopy(mBuffer, mPosition, buffer, offset, size);
            mPosition += size;
            return size;
        }
    }
}
