package com.firstapp.app.helperclasses;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** User settings kept in SharedPreferences "settings": theme mode and the name used in the Home greeting. */
public final class ThemePrefs {

    public static final String PREFS = "settings";
    public static final String KEY_THEME_MODE = "theme_mode";
    public static final String KEY_USER_NAME = "user_name";

    public static final String MODE_SYSTEM = "system";
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";

    private ThemePrefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getMode(Context context) {
        return prefs(context).getString(KEY_THEME_MODE, MODE_SYSTEM);
    }

    /** Saves the mode and applies it at once (AppCompat recreates the open screens). */
    public static void setMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply();
        AppCompatDelegate.setDefaultNightMode(toNightMode(mode));
    }

    public static void applySavedMode(Context context) {
        AppCompatDelegate.setDefaultNightMode(toNightMode(getMode(context)));
    }

    private static int toNightMode(String mode) {
        if (MODE_LIGHT.equals(mode)) return AppCompatDelegate.MODE_NIGHT_NO;
        if (MODE_DARK.equals(mode)) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    public static String getUserName(Context context) {
        return prefs(context).getString(KEY_USER_NAME, "");
    }

    public static void setUserName(Context context, String name) {
        prefs(context).edit().putString(KEY_USER_NAME, name == null ? "" : name.trim()).apply();
    }
}
