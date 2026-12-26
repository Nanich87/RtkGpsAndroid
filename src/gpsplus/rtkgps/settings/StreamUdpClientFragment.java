package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;

import javax.annotation.Nonnull;

import gpsplus.rtklib.RtkServerSettings.TransportSettings;
import gpsplus.rtklib.constants.StreamType;

public class StreamUdpClientFragment {

    private static final String KEY_HOST = "stream_udp_client_host";
    private static final String KEY_PORT = "stream_udp_client_port";

    public static final class Value implements TransportSettings, Cloneable {
        private String host;
        private int port;

        public static final String DEFAULT_HOST = "localhost";
        public static final int DEFAULT_PORT = 46434;

        public Value() {
            host = DEFAULT_HOST;
            port = DEFAULT_PORT;
        }

        public Value setHost(@Nonnull String host) {
            if (host == null) throw new NullPointerException();
            this.host = host;
            return this;
        }

        public Value setPort(int port) {
            if (port <= 0 || port > 65535) throw new IllegalArgumentException();
            this.port = port;
            return this;
        }

        @Override
        public StreamType getType() {
            return StreamType.UDPCLI;
        }

        @Override
        public String getPath() {
            return SettingsHelper.encodeNtripTcpPath(
                    null,
                    null,
                    host,
                    String.valueOf(port),
                    null,
                    null
                    );
        }

        @Override
        protected Value clone() {
            try {
                return (Value)super.clone();
            } catch (CloneNotSupportedException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public Value copy() {
            return clone();
        }
    }

    public static void setDefaultValue(Context ctx, String sharedPrefsName, Value value) {
        final SharedPreferences prefs;
        prefs = ctx.getSharedPreferences(sharedPrefsName, Context.MODE_PRIVATE);

        prefs.edit()
            .putString(KEY_HOST, value.host)
            .putString(KEY_PORT, String.valueOf(value.port))
            .apply();
    }

    public static Value readSettings(SharedPreferences prefs) {
        return new Value()
            .setHost(prefs.getString(KEY_HOST, ""))
            .setPort(Integer.valueOf(prefs.getString(KEY_PORT, "0")))
            ;
    }

    public static String readSummary(SharedPreferences prefs) {
        return "udp:" + readSettings(prefs).getPath();
    }

}
