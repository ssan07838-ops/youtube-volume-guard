package jp.example.youtubevolumeguard;

import android.content.Context;
import android.content.SharedPreferences;

/** 設定の保存（端末内に保存されるため再起動後も保持される）。 */
public final class Prefs {

    public static final int DEFAULT_PERCENT = 10;
    private static final String FILE = "settings";
    private static final String KEY_PERCENT = "volume_percent";
    private static final String KEY_ENABLED = "enabled";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static int getPercent(Context c) {
        return VolumeCalculator.clampPercent(sp(c).getInt(KEY_PERCENT, DEFAULT_PERCENT));
    }

    public static void setPercent(Context c, int percent) {
        sp(c).edit().putInt(KEY_PERCENT, VolumeCalculator.clampPercent(percent)).apply();
    }

    public static boolean isEnabled(Context c) {
        return sp(c).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context c, boolean enabled) {
        sp(c).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }
}
