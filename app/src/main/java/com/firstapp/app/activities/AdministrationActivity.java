package com.firstapp.app.activities;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.BookIntents;
import com.firstapp.app.helperclasses.ThemePrefs;
import com.firstapp.app.objects.Book;
import com.firstapp.app.views.BookCoverView;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Home: the launcher screen (mockups Main.dc.html / AL-Home.dc.html). */
public class AdministrationActivity extends AbstractActivity {

    private static final int RECENT_LIMIT = 10;
    private static final int SHELF_CHIPS = 4;

    private Database db;
    private TextView greetingTxt, totalTxt, percentTxt, breakdownTxt, noShelvesTxt;
    private ProgressBar progressBar;
    private View contentView, emptyView;
    private ChipGroup shelvesGroup;
    private RecentAdapter recentAdapter;

    @Override
    protected int getNavTab() {
        return TAB_HOME;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_administration);
        db = Database.getInstance(this);

        greetingTxt = findViewById(R.id.home_greeting);
        totalTxt = findViewById(R.id.home_total);
        percentTxt = findViewById(R.id.home_percent);
        breakdownTxt = findViewById(R.id.home_breakdown);
        progressBar = findViewById(R.id.home_progress);
        contentView = findViewById(R.id.home_content);
        emptyView = findViewById(R.id.home_empty);
        shelvesGroup = findViewById(R.id.home_shelves);
        noShelvesTxt = findViewById(R.id.home_no_shelves);

        RecyclerView recentRv = findViewById(R.id.home_recent);
        recentAdapter = new RecentAdapter();
        recentRv.setAdapter(recentAdapter);

        findViewById(R.id.home_search).setOnClickListener(v -> BookIntents.openLibrary(this, null, true));
        findViewById(R.id.home_see_all).setOnClickListener(v -> BookIntents.openLibrary(this, null, false));
        findViewById(R.id.home_empty_scan).setOnClickListener(v -> startScanFlow());
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindGreeting();
        bindLibrary();
    }

    private void bindGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int greetingRes = hour < 12 ? R.string.home_greeting_morning
                : hour < 18 ? R.string.home_greeting_afternoon : R.string.home_greeting_evening;
        String greeting = getString(greetingRes);
        String name = ThemePrefs.getUserName(this);
        greetingTxt.setText(name.isEmpty() ? greeting : getString(R.string.home_greeting_with_name, greeting, name));
    }

    private void bindLibrary() {
        int total = db.getBooksNUmber();
        boolean empty = total == 0;
        contentView.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) return;

        int read = db.getBooksReadNumber();
        int lent = db.getBooksLentNumber();
        int waiting = Math.max(0, total - read);
        int percent = (read * 100) / total; // rounded down, like Stats

        totalTxt.setText(String.valueOf(total));
        percentTxt.setText(getString(R.string.home_percent_read, percent));
        progressBar.setProgress(percent);

        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendStat(sb, read, getString(R.string.home_read));
        sb.append("     ");
        appendStat(sb, waiting, getString(R.string.home_waiting));
        sb.append("     ");
        appendStat(sb, lent, getString(R.string.home_lent_out));
        breakdownTxt.setText(sb);

        recentAdapter.setBooks(db.getRecentBooks(RECENT_LIMIT));
        bindShelves(db.getCategoryCounts());
    }

    /** "25 read": the number bold in the primary text colour, the word muted. */
    private void appendStat(SpannableStringBuilder sb, int number, String label) {
        int start = sb.length();
        sb.append(String.valueOf(number));
        sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(ContextCompat.getColor(this, R.color.lp_on_background)),
                start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(' ').append(label);
    }

    private void bindShelves(LinkedHashMap<String, Integer> counts) {
        shelvesGroup.removeAllViews();
        noShelvesTxt.setVisibility(counts.isEmpty() ? View.VISIBLE : View.GONE);
        int shown = 0;
        LayoutInflater inflater = getLayoutInflater();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (shown == SHELF_CHIPS) break;
            String name = entry.getKey();
            TextView chip = (TextView) inflater.inflate(R.layout.item_shelf_pill, shelvesGroup, false);
            SpannableStringBuilder text = new SpannableStringBuilder(name).append("  ");
            int start = text.length();
            text.append(String.valueOf(entry.getValue()));
            text.setSpan(new ForegroundColorSpan(ContextCompat.getColor(this, R.color.lp_accent)),
                    start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            chip.setText(text);
            chip.setContentDescription(getResources().getQuantityString(R.plurals.shelf_count_description, entry.getValue(), name, entry.getValue()));
            chip.setOnClickListener(v -> BookIntents.openLibrary(this, name, false));
            shelvesGroup.addView(chip);
            shown++;
        }
        int more = counts.size() - shown;
        if (more > 0) {
            TextView chip = (TextView) inflater.inflate(R.layout.item_shelf_pill, shelvesGroup, false);
            chip.setText(getString(R.string.home_more_shelves, more));
            chip.setOnClickListener(v -> startActivity(
                    new android.content.Intent(this, ViewCategoriesActivity.class)));
            shelvesGroup.addView(chip);
        }
    }

    private class RecentAdapter extends RecyclerView.Adapter<RecentAdapter.Holder> {
        private final List<Book> books = new ArrayList<>();

        @SuppressWarnings("NotifyDataSetChanged")
        void setBooks(List<Book> newBooks) {
            books.clear();
            books.addAll(newBooks);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_recent_cover, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Book book = books.get(position);
            holder.cover.setBook(book);
            holder.cover.setOnClickListener(v -> BookIntents.openBook(AdministrationActivity.this, book));
        }

        @Override
        public int getItemCount() {
            return books.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            final BookCoverView cover;

            Holder(@NonNull View itemView) {
                super(itemView);
                cover = itemView.findViewById(R.id.cover);
            }
        }
    }
}
