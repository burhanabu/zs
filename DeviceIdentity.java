package com.officehelp.staff;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import java.util.Locale;

public class DeviceIdentity {
    private static final String PREFS = "oh_staff_prefs";
    private static final String KEY_ID = "staff_device_id";

    public static String getOrCreateId(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String existing = sp.getString(KEY_ID, null);
        if (existing != null && !existing.isEmpty()) {
            return existing;
        }
        String androidId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (androidId == null || androidId.trim().isEmpty()) {
            androidId = String.valueOf(Math.abs((Build.MODEL + Build.SERIAL + System.nanoTime()).hashCode()));
        }
        String cleanModel = Build.MODEL.replaceAll("[^a-zA-Z0-9]", "");
        if (cleanModel.length() > 10) cleanModel = cleanModel.substring(0, 10);
        String suffix = androidId.length() > 6 ? androidId.substring(androidId.length() - 6) : androidId;
        String id = (cleanModel + "_" + suffix).toUpperCase(Locale.US);
        sp.edit().putString(KEY_ID, id).apply();
        return id;
    }

    public static String getLabel(Context ctx) {
        return Build.MANUFACTURER + " " + Build.MODEL + " (Android " + Build.VERSION.RELEASE + ")";
    }
}
