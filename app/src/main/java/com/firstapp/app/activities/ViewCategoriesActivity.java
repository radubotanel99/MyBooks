package com.firstapp.app.activities;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.BookIntents;
import com.firstapp.app.views.AddCategorySheet;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Map;

/**
 * Shelves (categories): tap a shelf to see its books in the Library; delete an empty shelf from
 * its menu; "New shelf" opens {@link AddCategorySheet}. Rename is not offered: the data layer has
 * no rename.
 */
public class ViewCategoriesActivity extends AbstractActivity {

    private Database db;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_categories);
        showBlurredBackground();
        db = Database.getInstance(ViewCategoriesActivity.this);
        list = findViewById(R.id.shelves_list);

        findViewById(R.id.shelves_back).setOnClickListener(v -> finish());
        findViewById(R.id.addCatButton).setOnClickListener(v ->
                new AddCategorySheet().show(getSupportFragmentManager(), AddCategorySheet.TAG));
        getSupportFragmentManager().setFragmentResultListener(AddCategorySheet.RESULT_KEY, this,
                (key, result) -> loadShelves());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadShelves();
    }

    private void loadShelves() {
        list.removeAllViews();
        Map<String, Integer> counts = db.getCategoryCounts();
        findViewById(R.id.shelves_empty).setVisibility(counts.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = getLayoutInflater();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            String name = e.getKey();
            int count = e.getValue();
            View card = inflater.inflate(R.layout.item_shelf_row, list, false);
            View row = card.findViewById(R.id.shelf_row);
            ((TextView) card.findViewById(R.id.shelf_name)).setText(name);
            ((TextView) card.findViewById(R.id.shelf_count)).setText(String.valueOf(count));
            row.setContentDescription(getResources().getQuantityString(R.plurals.shelf_count_description, count, name, count));
            row.setOnClickListener(v -> BookIntents.openLibrary(this, name, false));
            View more = card.findViewById(R.id.shelf_more);
            more.setOnClickListener(v -> showShelfMenu(more, name));
            row.setOnLongClickListener(v -> {
                showShelfMenu(more, name);
                return true;
            });
            list.addView(card);
        }
    }

    private void showShelfMenu(View anchor, String name) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.action_delete);
        menu.setOnMenuItemClickListener(item -> {
            confirmDelete(name);
            return true;
        });
        menu.show();
    }

    /** Same flow and messages as the old CategoryView: confirm, then delete only if empty. */
    private void confirmDelete(String name) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.shelf_delete_title)
                .setMessage(getString(R.string.shelf_delete_message, name))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> {
                    if (!db.hasBooksInCategory(name)) {
                        db.deleteCategory(name);
                        loadShelves();
                    } else {
                        Toast.makeText(this, R.string.shelf_delete_not_empty, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }
}
