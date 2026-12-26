/*
 * [INPUT]: 應用程式 SharedPreferences
 * [OUTPUT]: 雙字幕開關、預設語言、三種位置、樣式與時間偏移
 * [POS]: App 設定與播放器共用的持久化介面
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
package io.github.nekoouo.extension.netflix.dualsubs;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Isolated SharedPreferences store ("neko_netflix_dual_subs") for dual subtitle settings.
 */
public final class DualSubsPrefs {
    public static final String PREFS_NAME = "neko_netflix_dual_subs";

    public static final int POS_TOP = 0;
    public static final int POS_BOTTOM_ABOVE_PRIMARY = 1;
    public static final int POS_BOTTOM_BELOW_PRIMARY = 2;

    public static final int SIZE_SMALL_SP = 14;
    public static final int SIZE_MEDIUM_SP = 18;
    public static final int SIZE_LARGE_SP = 22;

    public static final long OFFSET_STEP_MS = 250L;

    static final String DEFAULT_LANGUAGE = "en";
    private static final String KEY_OPACITY = "background_opacity";
    private static final int DEFAULT_OPACITY = 67;
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_PREFERRED_LANG = "preferred_language";
    private static final String KEY_PREFER_SDH = "prefer_sdh";
    private static final String KEY_POSITION = "position_mode";
    private static final String KEY_TEXT_SIZE_SP = "text_size_sp";
    private static final String KEY_OFFSET_MS = "offset_ms";

    private final SharedPreferences prefs;

    public DualSubsPrefs(Context context) {
        Context appCtx = context.getApplicationContext();
        this.prefs = (appCtx != null ? appCtx : context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isEnabled() {
        return prefs.getBoolean(KEY_ENABLED, false);
    }

    public void setEnabled(boolean enabled) {
        SharedPreferences.Editor editor = prefs.edit().putBoolean(KEY_ENABLED, enabled);
        if (enabled && getPreferredLanguage().isEmpty()) {
            editor.putString(KEY_PREFERRED_LANG, DEFAULT_LANGUAGE);
        }
        editor.apply();
    }

    void setDefaultLanguage(String language) {
        prefs.edit().putString(KEY_PREFERRED_LANG, language).apply();
    }

    int getOpacity() {
        return Math.max(0, Math.min(100, prefs.getInt(KEY_OPACITY, DEFAULT_OPACITY)));
    }

    void setOpacity(int percent) {
        prefs.edit().putInt(KEY_OPACITY, Math.max(0, Math.min(100, percent))).apply();
    }

    public String getPreferredLanguage() {
        String val = prefs.getString(KEY_PREFERRED_LANG, "");
        return val == null ? "" : val;
    }

    public boolean isPreferSdh() {
        return prefs.getBoolean(KEY_PREFER_SDH, false);
    }

    public void setPreferredTrack(String language, boolean preferSdh) {
        prefs.edit()
                .putBoolean(KEY_ENABLED, true)
                .putString(KEY_PREFERRED_LANG, language == null ? "" : language)
                .putBoolean(KEY_PREFER_SDH, preferSdh)
                .apply();
    }

    public int getPositionMode() {
        int mode = prefs.getInt(KEY_POSITION, POS_TOP);
        return validPosition(mode);
    }

    private static int validPosition(int mode) {
        return mode == POS_BOTTOM_ABOVE_PRIMARY || mode == POS_BOTTOM_BELOW_PRIMARY ? mode : POS_TOP;
    }

    int nextPosition() {
        switch (getPositionMode()) {
            case POS_TOP: return POS_BOTTOM_ABOVE_PRIMARY;
            case POS_BOTTOM_ABOVE_PRIMARY: return POS_BOTTOM_BELOW_PRIMARY;
            default: return POS_TOP;
        }
    }

    public void setPositionMode(int mode) {
        prefs.edit()
                .putInt(KEY_POSITION, validPosition(mode))
                .apply();
    }

    public int getTextSizeSp() {
        int sp = prefs.getInt(KEY_TEXT_SIZE_SP, SIZE_MEDIUM_SP);
        if (sp == SIZE_SMALL_SP || sp == SIZE_MEDIUM_SP || sp == SIZE_LARGE_SP) {
            return sp;
        }
        return SIZE_MEDIUM_SP;
    }

    public void setTextSizeSp(int sp) {
        prefs.edit().putInt(KEY_TEXT_SIZE_SP, sp).apply();
    }

    public long getOffsetMs() {
        return prefs.getLong(KEY_OFFSET_MS, 0L);
    }

    public void setOffsetMs(long offsetMs) {
        prefs.edit().putLong(KEY_OFFSET_MS, offsetMs).apply();
    }
}
