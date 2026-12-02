package com.firstapp.app.activities;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.firstapp.app.R;

/**
 * Base class of all screens: draws edge-to-edge under transparent system bars and adds the
 * system-bar insets to views that ask for them with an {@code android:tag}:
 * <ul>
 *   <li>{@code inset_top}: top padding += status bar</li>
 *   <li>{@code inset_bottom}: bottom padding += navigation bar (or keyboard, when it is taller)</li>
 *   <li>{@code inset_both}: both of the above</li>
 *   <li>{@code inset_margin_bottom}: bottom margin += navigation bar (floating nav bar, pinned buttons)</li>
 * </ul>
 */
public class AbstractActivity extends AppCompatActivity {

    private static final String TAG_TOP = "inset_top";
    private static final String TAG_BOTTOM = "inset_bottom";
    private static final String TAG_BOTH = "inset_both";
    private static final String TAG_MARGIN_BOTTOM = "inset_margin_bottom";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setUpEdgeToEdge();
    }

    private void setUpEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean night = isNightMode();
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!night);
        controller.setAppearanceLightNavigationBars(!night);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
    }

    protected boolean isNightMode() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    public void onContentChanged() {
        super.onContentChanged();
        View content = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            applyInsets(v, bars.top, Math.max(bars.bottom, ime.bottom), bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(content);
    }

    private void applyInsets(View view, int top, int bottomWithIme, int bottom) {
        Object tag = view.getTag();
        if (tag instanceof String) {
            String t = (String) tag;
            if (t.equals(TAG_TOP) || t.equals(TAG_BOTTOM) || t.equals(TAG_BOTH) || t.equals(TAG_MARGIN_BOTTOM)) {
                int[] original = originalSpacing(view);
                boolean addTop = t.equals(TAG_TOP) || t.equals(TAG_BOTH);
                boolean addBottom = t.equals(TAG_BOTTOM) || t.equals(TAG_BOTH);
                view.setPadding(original[0], original[1] + (addTop ? top : 0), original[2],
                        original[3] + (addBottom ? bottomWithIme : 0));
                if (t.equals(TAG_MARGIN_BOTTOM)
                        && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
                    lp.bottomMargin = original[4] + bottom;
                    view.setLayoutParams(lp);
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyInsets(group.getChildAt(i), top, bottomWithIme, bottom);
            }
        }
    }

    /** Padding (l, t, r, b) and bottom margin as they were in the layout, before any inset. */
    private int[] originalSpacing(View view) {
        Object saved = view.getTag(R.id.lp_inset_original);
        if (saved instanceof int[]) return (int[]) saved;
        int margin = view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).bottomMargin : 0;
        int[] original = {view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(),
                view.getPaddingBottom(), margin};
        view.setTag(R.id.lp_inset_original, original);
        return original;
    }

    /** Back to Home, closing the screens above it. */
    public void openAdministrationActivity() {
        Intent intent = new Intent(this, AdministrationActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }
}
