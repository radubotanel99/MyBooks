package com.firstapp.app.views;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Bottom sheets are edge-to-edge: keep their content above the navigation bar and keyboard. */
public final class SheetInsets {

    private SheetInsets() {}

    public static void padForNavigationBar(View content) {
        final int left = content.getPaddingLeft();
        final int top = content.getPaddingTop();
        final int right = content.getPaddingRight();
        final int bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(left, top, right, bottom + Math.max(bars.bottom, ime.bottom));
            return insets;
        });
    }
}
