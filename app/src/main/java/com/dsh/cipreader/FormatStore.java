package com.dsh.cipreader;

import android.content.Context;

/** Per-address display/write format override stored by catalog entry id. */
public final class FormatStore {
    private static final String PREFIX = "fmt:";

    private FormatStore() {
    }

    public static ValueFormat get(Context context, String entryId) {
        String name = CipSettings.prefs(context).getString(PREFIX + entryId, null);
        return ValueFormat.fromName(name);
    }

    public static void set(Context context, String entryId, ValueFormat format) {
        CipSettings.prefs(context).edit()
                .putString(PREFIX + entryId, format.name())
                .apply();
    }
}
