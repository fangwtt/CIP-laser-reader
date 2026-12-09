package com.dsh.cipreader;

import android.content.Context;
import android.content.SharedPreferences;

import com.dsh.cip.CipClient;

/** Shared connection settings for the table and auto-inspection activities. */
public final class CipSettings {
    public static final String PREFS = "cip_reader_settings";
    public static final String KEY_IP = "ip";
    public static final String KEY_PORT = "port";
    public static final String KEY_MODE = "mode";

    private CipSettings() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String host(Context context) {
        return prefs(context).getString(KEY_IP, "192.168.1.10").trim();
    }

    public static int port(Context context) {
        try {
            int port = Integer.parseInt(prefs(context).getString(KEY_PORT, "44818").trim());
            return port > 0 && port < 65536 ? port : 44818;
        } catch (NumberFormatException e) {
            return 44818;
        }
    }

    public static boolean connectedMode(Context context) {
        return prefs(context).getInt(KEY_MODE, 0) == 1;
    }

    public static void save(Context context, String host, int port, boolean connectedMode) {
        prefs(context).edit()
                .putString(KEY_IP, host)
                .putString(KEY_PORT, Integer.toString(port))
                .putInt(KEY_MODE, connectedMode ? 1 : 0)
                .apply();
    }

    public static CipClient newClient(Context context) {
        return new CipClient(host(context), port(context), 4000, connectedMode(context));
    }
}
