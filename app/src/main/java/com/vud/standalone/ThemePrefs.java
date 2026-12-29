package com.vud.standalone;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/**
 * 外观模式：0 跟随系统 / 1 浅色 / 2 深色。
 * 通过 attachBaseContext 包装 Configuration 的 uiMode，让 values-night 资源生效。
 */
public final class ThemePrefs {
    public static final int MODE_SYSTEM = 0;
    public static final int MODE_LIGHT = 1;
    public static final int MODE_DARK = 2;

    private static final String PREFS = "vud_settings";
    private static final String KEY_NIGHT = "night_mode";

    private ThemePrefs() {
    }

    public static int getMode(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getInt(KEY_NIGHT, MODE_SYSTEM);
    }

    public static void setMode(Context ctx, int mode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_NIGHT, mode).apply();
    }

    public static Context wrap(Context base) {
        int mode = getMode(base);
        if (mode == MODE_SYSTEM) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        int night = (mode == MODE_DARK)
                ? Configuration.UI_MODE_NIGHT_YES
                : Configuration.UI_MODE_NIGHT_NO;
        cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return base.createConfigurationContext(cfg);
    }
}
