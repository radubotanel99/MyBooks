package com.firstapp.app.activities;

import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.views.RingProgressView;
import com.firstapp.app.views.ScrimView;

import java.util.Map;

/** Stats, "Reading life" (mockups A-Stats / AL-Stats). The numbers come from the same queries as before. */
public class StatsActivity extends AbstractActivity {

    private Database db;
    private RingProgressView ring;
    private boolean ringAnimated;

    @Override
    protected int getNavTab() {
        return TAB_STATS;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stats);
        db = Database.getInstance(StatsActivity.this);
        ring = findViewById(R.id.stats_ring);
        ((ScrimView) findViewById(R.id.stats_scrim)).setPreset(ScrimView.PRESET_STATS);
        ImageView photo = findViewById(R.id.stats_photo);
        photo.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> cropAround(photo, 0.7f, 0.3f));
        // Animate the ring only the first time the screen is shown.
        ringAnimated = savedInstanceState != null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindNumbers();
    }

    private void bindNumbers() {
        int booksNumber = db.getBooksNUmber();
        int readBooks = db.getBooksReadNumber();

        ((TextView) findViewById(R.id.booksCountTextView)).setText(String.valueOf(booksNumber));
        ((TextView) findViewById(R.id.booksReadCountTextView)).setText(
                getString(R.string.stats_read_to_go, readBooks, Math.max(0, booksNumber - readBooks)));
        ((TextView) findViewById(R.id.stats_read_number)).setText(String.valueOf(readBooks));
        ((TextView) findViewById(R.id.booksLentCountTextView)).setText(String.valueOf(db.getBooksLentNumber()));
        ((TextView) findViewById(R.id.booksDigitalCountTextView)).setText(String.valueOf(db.getBooksDigitalNumber()));

        // Same rounding as before: whole percent, rounded down.
        int percent = booksNumber > 0 ? (readBooks * 100) / booksNumber : 0;
        ring.setProgress(percent / 100f, !ringAnimated);
        ringAnimated = true;
        ring.setContentDescription(getResources().getQuantityString(R.plurals.stats_ring_description, booksNumber, readBooks, booksNumber, percent));

        bindShelves();
    }

    private void bindShelves() {
        LinearLayout container = findViewById(R.id.stats_shelves);
        container.removeAllViews();
        Map<String, Integer> counts = db.getCategoryCounts(); // sorted by count, largest first
        LayoutInflater inflater = getLayoutInflater();
        if (counts.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.stats_no_shelves);
            empty.setTextAppearance(R.style.TextAppearance_Lamplight_Body_Muted);
            empty.setPadding(0, 0, 0, dp(8));
            container.addView(empty);
            return;
        }
        int max = 0;
        for (int c : counts.values()) max = Math.max(max, c);
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            View row = inflater.inflate(R.layout.item_stats_shelf, container, false);
            int count = e.getValue();
            ((TextView) row.findViewById(R.id.shelf_name)).setText(e.getKey());
            ((TextView) row.findViewById(R.id.shelf_count)).setText(String.valueOf(count));
            View bar = row.findViewById(R.id.shelf_bar);
            View rest = row.findViewById(R.id.shelf_rest);
            // An empty shelf shows no bar; a non-empty one at least a dot.
            float barWeight = max == 0 ? 0f : Math.max(count, count > 0 ? max * 0.03f : 0f);
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).weight = barWeight;
            ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = Math.max(0f, max - barWeight);
            if (max == 0) ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1f;
            row.setContentDescription(getResources().getQuantityString(R.plurals.shelf_count_description, count, e.getKey(), count));
            container.addView(row);
            row.setPadding(0, dp(4), 0, dp(4));
        }
    }

    /** centerCrop, but keeping the given point of the photo (fractions of its size) in view. */
    private static void cropAround(ImageView view, float fx, float fy) {
        Drawable d = view.getDrawable();
        int vw = view.getWidth(), vh = view.getHeight();
        if (d == null || vw == 0 || vh == 0) return;
        int dw = d.getIntrinsicWidth(), dh = d.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;
        float scale = Math.max(vw / (float) dw, vh / (float) dh);
        float extraX = dw * scale - vw, extraY = dh * scale - vh;
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(-extraX * fx, -extraY * fy);
        view.setImageMatrix(m);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
