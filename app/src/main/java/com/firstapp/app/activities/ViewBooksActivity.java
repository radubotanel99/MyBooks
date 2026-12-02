package com.firstapp.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.FilterListener;
import com.firstapp.app.objects.Book;
import com.firstapp.app.views.BookGridAdapter;
import com.firstapp.app.views.FilterBottomSheet;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Library (mockups A-Library / AL-Library): search, quick filter chips, the filter sheet and a
 * 3-column grid of covers.
 *
 * Filter state is the same model the filter sheet has always used (author / category / read /
 * lent, each on or off with a value). The quick chips set that same state, so chips and sheet
 * always agree. Filtering runs in memory over all books, with the same matching rules as the old
 * SQL query (exact author and category, read and lent flags).
 */
public class ViewBooksActivity extends AbstractActivity implements FilterListener {

    public static final String EXTRA_CATEGORY = "EXTRA_CATEGORY";
    public static final String EXTRA_FOCUS_SEARCH = "EXTRA_FOCUS_SEARCH";
    public static final String EXTRA_CLEAR_FILTERS = "EXTRA_CLEAR_FILTERS";

    private static final String STATE_FILTERS = "filters";

    private Database db;
    private ArrayList<Book> allBooks = new ArrayList<>();
    private BookGridAdapter adapter;
    private EditText searchEditText;
    private View searchClear, filterDot, emptyView;
    private TextView countTxt;
    private ChipGroup chipGroup;
    private List<String> chipCategories = new ArrayList<>();

    private boolean authorFilterIsChecked, categoryFilterIsChecked, readFilterIsChecked, lentFilterIsChecked,
            readRdBtnChecked, lentRdBtnChecked;
    private String authorSelected, categorySelected;

    @Override
    protected int getNavTab() {
        return TAB_LIBRARY;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_books);
        db = Database.getInstance(this);
        showBlurredBackground();

        countTxt = findViewById(R.id.library_count);
        chipGroup = findViewById(R.id.library_chips);
        emptyView = findViewById(R.id.library_empty);
        filterDot = findViewById(R.id.filterDot);
        searchClear = findViewById(R.id.searchClear);

        RecyclerView booksRV = findViewById(R.id.idRVBooks);
        booksRV.setLayoutManager(new GridLayoutManager(this, 3));
        float density = getResources().getDisplayMetrics().density;
        booksRV.addItemDecoration(new BookGridAdapter.GridSpacing(Math.round(12 * density), Math.round(20 * density)));
        adapter = new BookGridAdapter();
        booksRV.setAdapter(adapter);

        searchEditText = findViewById(R.id.searchEditText);
        searchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchClear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                showBooks();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        searchClear.setOnClickListener(v -> searchEditText.setText(""));

        findViewById(R.id.filterButton).setOnClickListener(v -> {
            FilterBottomSheet sheet = FilterBottomSheet.newInstance(authorFilterIsChecked, categoryFilterIsChecked,
                    readFilterIsChecked, lentFilterIsChecked, readRdBtnChecked, lentRdBtnChecked,
                    authorSelected, categorySelected);
            sheet.show(getSupportFragmentManager(), "filters");
        });
        findViewById(R.id.library_clear_filters).setOnClickListener(v -> {
            clearFilters();
            searchEditText.setText("");
            showBooks();
        });

        if (savedInstanceState != null) {
            restoreFilters(savedInstanceState.getBundle(STATE_FILTERS));
        }
        handleExtras(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleExtras(intent);
        showBooks();
    }

    @Override
    protected void onResume() {
        super.onResume();
        allBooks = db.allBooks();
        buildChips();
        showBooks();
    }

    private void handleExtras(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra(EXTRA_CLEAR_FILTERS, false)) {
            clearFilters();
            searchEditText.setText("");
        }
        String category = intent.getStringExtra(EXTRA_CATEGORY);
        if (category != null) {
            clearFilters();
            searchEditText.setText("");
            categoryFilterIsChecked = true;
            categorySelected = category;
        }
        if (intent.getBooleanExtra(EXTRA_FOCUS_SEARCH, false)) {
            searchEditText.requestFocus();
            searchEditText.post(() -> {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchEditText, InputMethodManager.SHOW_IMPLICIT);
            });
        }
        // Extras are one-shot: returning to this screen later must not re-apply them.
        intent.removeExtra(EXTRA_CATEGORY);
        intent.removeExtra(EXTRA_FOCUS_SEARCH);
        intent.removeExtra(EXTRA_CLEAR_FILTERS);
    }

    // ----- Filtering -----

    private void showBooks() {
        String[] words = plainText(searchEditText.getText().toString()).trim().split("\\s+");
        ArrayList<Book> filtered = new ArrayList<>();
        for (Book book : allBooks) {
            if (matchesFilters(book) && matchesSearch(book, words)) {
                filtered.add(book);
            }
        }
        adapter.submitList(filtered);
        countTxt.setText(getResources().getQuantityString(R.plurals.library_count, filtered.size(), filtered.size()));
        emptyView.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        filterDot.setVisibility(anyFilterActive() ? View.VISIBLE : View.GONE);
        syncChips();
    }

    private boolean matchesFilters(Book book) {
        if (authorFilterIsChecked && (book.getAuthor() == null
                || !nullToEmpty(book.getAuthor().getName()).equals(nullToEmpty(authorSelected)))) {
            return false;
        }
        if (categoryFilterIsChecked && (book.getCategory() == null
                || !nullToEmpty(book.getCategory().getName()).equals(nullToEmpty(categorySelected)))) {
            return false;
        }
        if (readFilterIsChecked && book.isRead() != readRdBtnChecked) return false;
        if (lentFilterIsChecked && book.isLent() != lentRdBtnChecked) return false;
        return true;
    }

    /** Every search word must appear in the title, author or ISBN (accents and case ignored). */
    private static boolean matchesSearch(Book book, String[] words) {
        String haystack = plainText(book.getTitle()) + " "
                + plainText(book.getAuthor() != null ? book.getAuthor().getName() : "") + " "
                + plainText(book.getISBN());
        for (String word : words) {
            if (!haystack.contains(word)) return false;
        }
        return true;
    }

    private static String plainText(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private boolean anyFilterActive() {
        return authorFilterIsChecked || categoryFilterIsChecked || readFilterIsChecked || lentFilterIsChecked;
    }

    private void clearFilters() {
        authorFilterIsChecked = categoryFilterIsChecked = readFilterIsChecked = lentFilterIsChecked = false;
        readRdBtnChecked = lentRdBtnChecked = false;
        authorSelected = categorySelected = null;
    }

    @Override
    public void onFiltersApplied(boolean authorChecked, boolean categoryChecked, boolean readChecked, boolean lentChecked,
                                 boolean readRdBtnChecked, boolean lentRdBtnChecked, String authorSelected,
                                 String categorySelected) {
        this.authorFilterIsChecked = authorChecked;
        this.categoryFilterIsChecked = categoryChecked;
        this.readFilterIsChecked = readChecked;
        this.lentFilterIsChecked = lentChecked;
        this.readRdBtnChecked = readRdBtnChecked;
        this.lentRdBtnChecked = lentRdBtnChecked;
        this.authorSelected = authorSelected;
        this.categorySelected = categorySelected;
        showBooks();
    }

    // ----- Quick filter chips -----

    private static final int CHIP_ALL = -1, CHIP_UNREAD = -2, CHIP_READ = -3, CHIP_LENT = -4;

    private void buildChips() {
        List<String> categories = new ArrayList<>(db.getCategoryCounts().keySet());
        if (chipGroup.getChildCount() > 0 && categories.equals(chipCategories)) return;
        chipCategories = categories;
        chipGroup.removeAllViews();
        addChip(getString(R.string.chip_all), CHIP_ALL);
        addChip(getString(R.string.chip_unread), CHIP_UNREAD);
        addChip(getString(R.string.chip_read), CHIP_READ);
        addChip(getString(R.string.chip_lent), CHIP_LENT);
        for (int i = 0; i < categories.size(); i++) {
            addChip(categories.get(i), i);
        }
    }

    private void addChip(String text, int key) {
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_filter_chip, chipGroup, false);
        chip.setText(text);
        chip.setTag(key);
        chip.setOnClickListener(v -> onChipClicked(key));
        chipGroup.addView(chip);
    }

    private void onChipClicked(int key) {
        if (key == CHIP_ALL) {
            clearFilters();
        } else if (key == CHIP_UNREAD || key == CHIP_READ) {
            boolean wantRead = key == CHIP_READ;
            if (readFilterIsChecked && readRdBtnChecked == wantRead) {
                readFilterIsChecked = false;
            } else {
                readFilterIsChecked = true;
                readRdBtnChecked = wantRead;
            }
        } else if (key == CHIP_LENT) {
            if (lentFilterIsChecked && lentRdBtnChecked) {
                lentFilterIsChecked = false;
            } else {
                lentFilterIsChecked = true;
                lentRdBtnChecked = true;
            }
        } else {
            String category = chipCategories.get(key);
            if (categoryFilterIsChecked && category.equals(categorySelected)) {
                categoryFilterIsChecked = false;
                categorySelected = null;
            } else {
                categoryFilterIsChecked = true;
                categorySelected = category;
            }
        }
        showBooks();
    }

    /** Chips show the current filter state (also after the filter sheet changed it). */
    private void syncChips() {
        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            Chip chip = (Chip) chipGroup.getChildAt(i);
            int key = (int) chip.getTag();
            boolean checked;
            if (key == CHIP_ALL) checked = !anyFilterActive();
            else if (key == CHIP_UNREAD) checked = readFilterIsChecked && !readRdBtnChecked;
            else if (key == CHIP_READ) checked = readFilterIsChecked && readRdBtnChecked;
            else if (key == CHIP_LENT) checked = lentFilterIsChecked && lentRdBtnChecked;
            else checked = categoryFilterIsChecked && chipCategories.get(key).equals(categorySelected);
            chip.setChecked(checked);
        }
    }

    // ----- State -----

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        Bundle f = new Bundle();
        f.putBooleanArray("on", new boolean[]{authorFilterIsChecked, categoryFilterIsChecked,
                readFilterIsChecked, lentFilterIsChecked, readRdBtnChecked, lentRdBtnChecked});
        f.putString("author", authorSelected);
        f.putString("category", categorySelected);
        outState.putBundle(STATE_FILTERS, f);
    }

    private void restoreFilters(Bundle f) {
        if (f == null) return;
        boolean[] on = f.getBooleanArray("on");
        if (on == null || on.length != 6) return;
        authorFilterIsChecked = on[0];
        categoryFilterIsChecked = on[1];
        readFilterIsChecked = on[2];
        lentFilterIsChecked = on[3];
        readRdBtnChecked = on[4];
        lentRdBtnChecked = on[5];
        authorSelected = f.getString("author");
        categorySelected = f.getString("category");
    }
}
