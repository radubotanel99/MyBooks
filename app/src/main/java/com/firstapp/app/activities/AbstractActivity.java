package com.firstapp.app.activities;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.firstapp.app.R;
import com.firstapp.app.helperclasses.BlurHelper;
import com.firstapp.app.helperclasses.ScanFlow;
import com.firstapp.app.views.AddBookSheet;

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

    /** Which bottom-navigation tab a screen is; TAB_NONE screens have no bottom bar. */
    public static final int TAB_NONE = 0;
    public static final int TAB_HOME = 1;
    public static final int TAB_LIBRARY = 2;
    public static final int TAB_STATS = 3;
    public static final int TAB_MORE = 4;

    private ScanFlow scanFlow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setUpEdgeToEdge();
        if (getNavTab() != TAB_NONE) {
            // Registers an Activity Result launcher, so it must be created here.
            scanFlow = new ScanFlow(this);
        }
        if (getNavTab() != TAB_NONE && getNavTab() != TAB_HOME) {
            // Back from a top-level screen goes Home; back on Home exits.
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    openAdministrationActivity();
                    finish();
                    overridePendingTransition(0, 0);
                }
            });
        }
    }

    /** Top-level screens return their tab here. */
    protected int getNavTab() {
        return TAB_NONE;
    }

    /** Barcode scan → lookup → pre-filled book form. Available on top-level screens. */
    public void startScanFlow() {
        if (scanFlow != null) scanFlow.start();
    }

    /** The bottom bar's Scan button: "Scan barcode" or "Add manually". */
    public void showAddBookSheet() {
        if (getSupportFragmentManager().findFragmentByTag(AddBookSheet.TAG) == null) {
            new AddBookSheet().show(getSupportFragmentManager(), AddBookSheet.TAG);
        }
    }

    private void setUpBottomNav() {
        View nav = findViewById(R.id.bottom_nav);
        if (nav == null) return;
        int tab = getNavTab();
        bindNavItem(R.id.nav_home, R.id.nav_home_icon, R.id.nav_home_label, TAB_HOME, tab);
        bindNavItem(R.id.nav_library, R.id.nav_library_icon, R.id.nav_library_label, TAB_LIBRARY, tab);
        bindNavItem(R.id.nav_stats, R.id.nav_stats_icon, R.id.nav_stats_label, TAB_STATS, tab);
        bindNavItem(R.id.nav_more, R.id.nav_more_icon, R.id.nav_more_label, TAB_MORE, tab);
        findViewById(R.id.nav_scan).setOnClickListener(v -> showAddBookSheet());
    }

    private void bindNavItem(int itemId, int iconId, int labelId, int itemTab, int currentTab) {
        View item = findViewById(itemId);
        ImageView icon = findViewById(iconId);
        TextView label = findViewById(labelId);
        boolean active = itemTab == currentTab;
        int color = ContextCompat.getColor(this, active ? R.color.lp_accent : R.color.lp_on_background_muted);
        icon.setColorFilter(color);
        label.setTextColor(color);
        item.setSelected(active);
        item.setOnClickListener(v -> {
            if (!active) openTab(itemTab);
        });
    }

    /** Switches to a top-level screen without a transition flash. */
    protected void openTab(int tab) {
        if (tab == TAB_HOME) {
            openAdministrationActivity();
            if (getNavTab() != TAB_NONE) finish();
        } else {
            Class<?> target = tab == TAB_LIBRARY ? ViewBooksActivity.class
                    : tab == TAB_STATS ? StatsActivity.class : SettingsActivity.class;
            Intent intent = new Intent(this, target);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(intent);
        }
        overridePendingTransition(0, 0);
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
        setUpBottomNav();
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

    /** Blurred bg_lamplight photo for screens that include view_blurred_background. */
    protected void showBlurredBackground() {
        ImageView background = findViewById(R.id.blurred_background);
        if (background == null) return;
        BlurHelper.showBlurredResource(background, R.drawable.bg_lamplight);
        if (isNightMode()) {
            // Mockup: brightness(.55) on the blurred photo in dark mode.
            background.setColorFilter(0xFF8C8C8C, PorterDuff.Mode.MULTIPLY);
        }
    }

    /** Back to Home, closing the screens above it. */
    public void openAdministrationActivity() {
        Intent intent = new Intent(this, AdministrationActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }
}
