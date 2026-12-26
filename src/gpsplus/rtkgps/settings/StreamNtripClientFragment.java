package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;
import gpsplus.rtklib.RtkServerSettings.TransportSettings;
import gpsplus.rtklib.constants.StreamType;
import javax.annotation.Nonnull;

public class StreamNtripClientFragment {

    private static final String KEY_HOST = "stream_ntrip_client_host";
    private static final String KEY_PORT = "stream_ntrip_client_port";
    private static final String KEY_MOUNTPOINT = "stream_ntrip_client_mountpoint";
    private static final String KEY_USER = "stream_ntrip_client_user";
    private static final String KEY_PASSWORD = "stream_ntrip_client_password";

    public static final class Value implements TransportSettings, Cloneable {
        private @Nonnull String host;
        private int port;
        private @Nonnull String mountpoint;
        private @Nonnull String user;
        private @Nonnull String password;

        public static final String DEFAULT_HOST = "rt.igs-ip.net";
        public static final int DEFAULT_PORT = 2101;
        public static final String DEFAULT_MOUNTPOUNT = "BRST0";
        public static final String DEFAULT_USER = "request-user";
        public static final String DEFAULT_PASSWORD = "password";

        public Value() {
            host = DEFAULT_HOST;
            port = DEFAULT_PORT;
            mountpoint = DEFAULT_MOUNTPOUNT;
            user = DEFAULT_USER;
            password = DEFAULT_PASSWORD;
        }

        public Value setHost(@Nonnull String host) {
            if (host == null) throw new NullPointerException();
            this.host = host;
            return this;
        }

        public Value setPort(int port) {
            if (port <= 0 || port > 65535) {
                port = DEFAULT_PORT;
            }
            this.port = port;
            return this;
        }

        public Value setMountpoint(@Nonnull String mountpoint) {
            if (mountpoint == null) throw new NullPointerException();
            this.mountpoint = mountpoint;
            return this;
        }

        public Value setUser(@Nonnull String user) {
            if (user == null) throw new NullPointerException();
            this.user = user;
            return this;
        }

        public Value setPassword(@Nonnull String password) {
            if (password == null) throw new NullPointerException();
            this.password = password;
            return this;
        }

        @Override
        public StreamType getType() {
            return StreamType.NTRIPCLI;
        }

        @Override
        public String getPath() {
            return SettingsHelper.encodeNtripTcpPath(
                    user, password, host, String.valueOf(port), mountpoint, null);
        }

        public String getSummary() {
            return SettingsHelper.encodeNtripTcpPath(
                    user,
                    "".equals(password) ? null : "xxx",
                    host,
                    String.valueOf(port),
                    mountpoint,
                    null);
        }

        @Override
        protected Value clone() {
            try {
                return (Value) super.clone();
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
                .putString(KEY_MOUNTPOINT, value.mountpoint)
                .putString(KEY_USER, value.user)
                .putString(KEY_PASSWORD, value.password)
                .apply();
    }

    public static Value readSettings(SharedPreferences prefs) {
        return new Value()
                .setUser(prefs.getString(KEY_USER, ""))
                .setPassword(prefs.getString(KEY_PASSWORD, ""))
                .setHost(prefs.getString(KEY_HOST, ""))
                .setPort(Integer.valueOf(prefs.getString(KEY_PORT, "0")))
                .setMountpoint(prefs.getString(KEY_MOUNTPOINT, ""));
    }

    /** Without the user and the password */
    public static String readSummary(SharedPreferences prefs) {
        final Value v = readSettings(prefs);
        return "NTRIP: " + v.host + ":" + v.port + "/" + v.mountpoint;
    }
}
