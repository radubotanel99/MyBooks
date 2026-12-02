package com.firstapp.app.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.firstapp.app.BuildConfig;
import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.ThemePrefs;
import com.firstapp.app.helperclasses.ZipExporter;
import com.firstapp.app.helperclasses.ZipImporter;
import com.google.android.material.chip.ChipGroup;

/** More / Settings: appearance, shelves, backup (the existing export/import), about. */
public class SettingsActivity extends AbstractActivity {

    private Database db;
    private ZipImporter importer;

    @Override
    protected int getNavTab() {
        return TAB_MORE;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        showBlurredBackground();

        db = Database.getInstance(this);
        importer = new ZipImporter(SettingsActivity.this);

        setUpAppearance();

        bindRow(R.id.settings_shelves, R.drawable.ic_library, R.string.settings_shelves,
                R.string.settings_shelves_desc,
                v -> startActivity(new Intent(this, ViewCategoriesActivity.class)));
        bindRow(R.id.exportBtn, R.drawable.ic_export, R.string.settings_export,
                R.string.settings_export_desc, v -> {
                    requestStoragePermissions();
                    ZipExporter exporter = new ZipExporter();
                    exporter.exportToZip(SettingsActivity.this, "books", db.allBooks());
                });
        bindRow(R.id.importBtn, R.drawable.ic_import, R.string.settings_import,
                R.string.settings_import_desc, v -> {
                    requestStoragePermissions();
                    importer.openFilePicker();
                });

        ((TextView) findViewById(R.id.settings_version)).setText(
                getString(R.string.app_name) + " · " + getString(R.string.settings_version, BuildConfig.VERSION_NAME));
    }

    private void setUpAppearance() {
        ChipGroup group = findViewById(R.id.settings_theme_group);
        String mode = ThemePrefs.getMode(this);
        int checked = ThemePrefs.MODE_LIGHT.equals(mode) ? R.id.settings_theme_light
                : ThemePrefs.MODE_DARK.equals(mode) ? R.id.settings_theme_dark
                : R.id.settings_theme_system;
        group.check(checked);
        group.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            String newMode = id == R.id.settings_theme_light ? ThemePrefs.MODE_LIGHT
                    : id == R.id.settings_theme_dark ? ThemePrefs.MODE_DARK
                    : ThemePrefs.MODE_SYSTEM;
            if (!newMode.equals(ThemePrefs.getMode(this))) {
                ThemePrefs.setMode(this, newMode); // applies immediately (activities recreate)
            }
        });

        EditText name = findViewById(R.id.settings_name);
        name.setText(ThemePrefs.getUserName(this));
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                ThemePrefs.setUserName(SettingsActivity.this, s.toString().trim());
            }
        });
    }

    private void bindRow(int rowId, @DrawableRes int icon, @StringRes int title, @StringRes int desc,
                         View.OnClickListener click) {
        View row = findViewById(rowId);
        ((ImageView) row.findViewById(R.id.row_icon)).setImageResource(icon);
        ((TextView) row.findViewById(R.id.row_title)).setText(title);
        ((TextView) row.findViewById(R.id.row_desc)).setText(desc);
        row.setOnClickListener(click);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        importer.onActivityResult(this, requestCode, resultCode, data);
    }

    private void requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                }, 1);
            }
        }
    }
}
