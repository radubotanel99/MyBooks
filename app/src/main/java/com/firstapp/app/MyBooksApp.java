package com.firstapp.app;

import android.app.Application;

import com.firstapp.app.helperclasses.ThemePrefs;

/** Applies the saved Light / Dark / System choice before any screen is created. */
public class MyBooksApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ThemePrefs.applySavedMode(this);
    }
}
