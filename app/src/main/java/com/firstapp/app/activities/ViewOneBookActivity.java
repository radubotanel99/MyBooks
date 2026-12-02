package com.firstapp.app.activities;

import static com.firstapp.app.helperclasses.GeneralConstants.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Layout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.palette.graphics.Palette;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.BlurHelper;
import com.firstapp.app.helperclasses.CoverStore;
import com.firstapp.app.objects.Author;
import com.firstapp.app.objects.Book;
import com.firstapp.app.objects.Category;
import com.firstapp.app.views.BookCoverView;
import com.firstapp.app.views.SheetInsets;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Book detail (mockups A-Book / AL-Book). */
public class ViewOneBookActivity extends AbstractActivity {

    private static final Pattern YEAR = Pattern.compile("\\b(1[5-9]\\d\\d|20\\d\\d)\\b");

    private Database db;
    private int idBook;
    private String title, author, description, lentTo, category, publishedDate, publisher, isbn;
    private int copies, pages;
    private boolean isDigital, isLent, isRead;
    private String imagePath;

    private ImageView backdrop;
    private View backdropTint;
    private BookCoverView coverView;
    private TextView titleTextView, authorTextView, descriptionTextView, aboutToggle;
    private LinearLayout infoContainer;
    private Chip readChip, lendChip, ebookChip;
    private boolean descriptionExpanded;
    private String backdropFor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = Database.getInstance(this);
        setContentView(R.layout.activity_view_one_book);

        backdrop = findViewById(R.id.book_backdrop);
        backdropTint = findViewById(R.id.book_backdrop_tint);
        coverView = findViewById(R.id.bookImageView);
        titleTextView = findViewById(R.id.titleTextView);
        authorTextView = findViewById(R.id.authorTextView);
        descriptionTextView = findViewById(R.id.descriptionTextView);
        aboutToggle = findViewById(R.id.book_about_toggle);
        infoContainer = findViewById(R.id.book_info);
        readChip = findViewById(R.id.chip_read);
        lendChip = findViewById(R.id.chip_lend);
        ebookChip = findViewById(R.id.chip_ebook);

        getBookDataFromIntent();

        findViewById(R.id.book_back).setOnClickListener(v -> finish());
        findViewById(R.id.book_more).setOnClickListener(this::showMoreMenu);
        findViewById(R.id.editBookButton).setOnClickListener(v -> openEdit());
        findViewById(R.id.deleteBookButton).setOnClickListener(v -> confirmDelete());
        readChip.setOnClickListener(v -> {
            isRead = !isRead;
            saveBook();
        });
        ebookChip.setOnClickListener(v -> {
            isDigital = !isDigital;
            saveBook();
        });
        lendChip.setOnClickListener(v -> {
            lendChip.setChecked(isLent); // the sheet / dialog decides
            if (isLent) confirmReturned(); else showLendSheet();
        });
        aboutToggle.setOnClickListener(v -> {
            descriptionExpanded = !descriptionExpanded;
            descriptionTextView.setMaxLines(descriptionExpanded ? Integer.MAX_VALUE : 4);
            aboutToggle.setText(descriptionExpanded ? R.string.book_less : R.string.book_more);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reload: the book may have been edited meanwhile.
        Book book = db.getBook(idBook);
        if (book == null && idBook != 0) {
            finish();
            return;
        }
        if (book != null) readBook(book);
        displayBookInformation();
    }

    private void getBookDataFromIntent() {
        idBook = getIntent().getIntExtra(ID, 0);
        title = getIntent().getStringExtra(TITLE);
        author = getIntent().getStringExtra(AUTHOR);
        description = getIntent().getStringExtra(DESCRIPTION);
        copies = getIntent().getIntExtra(COPIES, 0);
        lentTo = getIntent().getStringExtra(LENT_TO);
        category = getIntent().getStringExtra(CATEGORY);
        publishedDate = getIntent().getStringExtra(PUBLISHED_DATE);
        publisher = getIntent().getStringExtra(PUBLISHER);
        pages = getIntent().getIntExtra(PAGE_COUNT, 0);
        isDigital = getIntent().getBooleanExtra(IS_DIGITAL, false);
        isLent = getIntent().getBooleanExtra(IS_LENT, false);
        isRead = getIntent().getBooleanExtra(IS_READ, false);
        imagePath = getIntent().getStringExtra(IMAGE);
    }

    private void readBook(Book book) {
        title = book.getTitle();
        author = book.getAuthor() != null ? book.getAuthor().getName() : "";
        description = book.getDescription();
        copies = book.getCopies();
        lentTo = book.getLentTo();
        category = book.getCategory() != null ? book.getCategory().getName() : "";
        publishedDate = book.getPublishedDate();
        publisher = book.getPublisher();
        pages = book.getPages();
        isbn = book.getISBN();
        isDigital = book.isDigital();
        isLent = book.isLent();
        isRead = book.isRead();
        imagePath = book.getImagePath();
    }

    private void displayBookInformation() {
        titleTextView.setText(isEmpty(title) ? getString(R.string.book_untitled) : title);
        authorTextView.setText(isEmpty(author) ? getString(R.string.book_no_author) : author);
        coverView.setCover(title, author, imagePath);
        bindBackdrop();
        bindStatusChips();
        bindInfoCard();
        bindDescription();
    }

    private void bindStatusChips() {
        readChip.setChecked(isRead);
        ebookChip.setChecked(isDigital);
        lendChip.setChecked(isLent);
        lendChip.setText(isLent && !isEmpty(lentTo) ? getString(R.string.book_lent_to, lentTo)
                : getString(R.string.book_lend));
    }

    // ----- Info card -----

    private void bindInfoCard() {
        List<String[]> fields = new ArrayList<>(); // label, value, span
        if (!isEmpty(category)) fields.add(new String[]{getString(R.string.book_shelf), category, "1"});
        if (pages > 0) fields.add(new String[]{getString(R.string.book_pages), String.valueOf(pages), "1"});
        if (copies > 0) fields.add(new String[]{getString(R.string.book_copies), String.valueOf(copies), "1"});
        if (!isEmpty(publisher)) fields.add(new String[]{getString(R.string.book_publisher), publisher, "2"});
        String year = yearOf(publishedDate);
        if (!isEmpty(year)) fields.add(new String[]{getString(R.string.book_year), year, "1"});
        if (!isEmpty(isbn)) fields.add(new String[]{getString(R.string.book_isbn), isbn, "2"});

        infoContainer.removeAllViews();
        findViewById(R.id.book_info_card).setVisibility(fields.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inflater = getLayoutInflater();
        LinearLayout row = null;
        int used = 0;
        for (String[] field : fields) {
            int span = Integer.parseInt(field[2]);
            if (row == null || used + span > 3) {
                if (row != null) padRow(row, used);
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                infoContainer.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                used = 0;
            }
            View item = inflater.inflate(R.layout.item_book_info, row, false);
            ((TextView) item.findViewById(R.id.info_label)).setText(field[0]);
            ((TextView) item.findViewById(R.id.info_value)).setText(field[1]);
            row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, span));
            used += span;
        }
        if (row != null) padRow(row, used);
    }

    private void padRow(LinearLayout row, int used) {
        if (used < 3) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 3 - used));
        }
    }

    /** A 4-digit year from the stored date ("JAN 1 2020", "2019-05-12", "2019"); else the raw text. */
    private static String yearOf(String date) {
        if (date == null || date.trim().isEmpty()) return "";
        Matcher m = YEAR.matcher(date);
        if (m.find()) return m.group(1);
        return date.trim().length() <= 12 ? date.trim() : "";
    }

    // ----- Description -----

    private void bindDescription() {
        View about = findViewById(R.id.book_about);
        if (isEmpty(description)) {
            about.setVisibility(View.GONE);
            return;
        }
        about.setVisibility(View.VISIBLE);
        descriptionTextView.setText(description.trim());
        descriptionTextView.setMaxLines(descriptionExpanded ? Integer.MAX_VALUE : 4);
        descriptionTextView.post(() -> {
            Layout layout = descriptionTextView.getLayout();
            boolean truncated = layout != null && layout.getLineCount() > 0
                    && (layout.getLineCount() > 4
                    || layout.getEllipsisCount(layout.getLineCount() - 1) > 0);
            aboutToggle.setVisibility(truncated || descriptionExpanded ? View.VISIBLE : View.GONE);
        });
    }

    // ----- Backdrop -----

    private void bindBackdrop() {
        String key = imagePath + "|" + title;
        if (key.equals(backdropFor)) return;
        backdropFor = key;
        Bitmap small = BlurHelper.showBlurredFile(backdrop, imagePath);
        int base = BookCoverView.placeholderColor(title);
        if (small != null) {
            base = Palette.from(small).generate().getDominantColor(base);
        } else {
            backdrop.setImageDrawable(new ColorDrawable(base));
        }
        boolean night = isNightMode();

        // Dimmed (dark: brightness .5, saturation .6) or washed out (light: 1.1, .5), as in the mockups.
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(night ? 0.6f : 0.5f);
        float scale = night ? 0.5f : 1.1f;
        ColorMatrix brightness = new ColorMatrix();
        brightness.setScale(scale, scale, scale, 1f);
        matrix.postConcat(brightness);
        backdrop.setColorFilter(new ColorMatrixColorFilter(matrix));

        int wash = ContextCompat.getColor(this, R.color.lp_backdrop_wash);
        int tint = night
                ? ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, Color.BLACK, 0.15f), 217)
                : ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, Color.WHITE, 0.72f), 230);
        GradientDrawable radial = new GradientDrawable();
        radial.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        radial.setColors(new int[]{tint, ColorUtils.blendARGB(tint, wash, 0.6f), wash});
        radial.setGradientCenter(0.5f, 0.2f);
        backdropTint.setBackground(radial);
        backdropTint.post(() -> {
            radial.setGradientRadius(Math.max(backdropTint.getWidth(), 1) * 1.05f);
            backdropTint.invalidate();
        });
    }

    // ----- Actions -----

    /** Saves the toggles through the existing updateBook, every other field unchanged. */
    private void saveBook() {
        if (idBook == 0) return;
        db.updateBook(idBook, title, author, category, description, String.valueOf(copies), lentTo,
                publisher, publishedDate, pages, isDigital, isLent, isRead, imagePath);
        bindStatusChips();
    }

    private void showLendSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.sheet_lend, new android.widget.FrameLayout(this), false);
        TextInputEditText input = view.findViewById(R.id.lend_input);
        Runnable save = () -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, R.string.lend_name_missing, Toast.LENGTH_SHORT).show();
                return;
            }
            isLent = true;
            lentTo = name;
            saveBook();
            sheet.dismiss();
        };
        view.findViewById(R.id.lend_save).setOnClickListener(v -> save.run());
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save.run();
                return true;
            }
            return false;
        });
        SheetInsets.padForNavigationBar(view.findViewById(R.id.lend_content));
        sheet.setContentView(view);
        sheet.show();
        input.requestFocus();
    }

    private void confirmReturned() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.lend_returned_title, isEmpty(lentTo) ? "…" : lentTo))
                .setMessage(R.string.lend_returned_message)
                .setPositiveButton(R.string.lend_mark_returned, (d, w) -> {
                    isLent = false;
                    lentTo = "";
                    saveBook();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showMoreMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.action_edit);
        menu.getMenu().add(0, 2, 1, R.string.action_share);
        menu.getMenu().add(0, 3, 2, R.string.action_delete);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) openEdit();
            else if (item.getItemId() == 2) share();
            else confirmDelete();
            return true;
        });
        menu.show();
    }

    private void share() {
        String text = isEmpty(author) ? title : getString(R.string.book_share_by, title, author);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, getString(R.string.book_share_chooser)));
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.book_delete_title)
                .setMessage(R.string.book_delete_message)
                .setPositiveButton(R.string.action_delete, (dialog, which) -> {
                    db.deleteBook(idBook);
                    CoverStore.delete(this, imagePath);
                    Toast.makeText(this, R.string.book_deleted, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openEdit() {
        Intent i = new Intent(this, AddBookActivity.class);
        Book bookToEdit = new Book(idBook, title, new Author(author), description, copies, lentTo,
                new Category(category), publishedDate, publisher, pages, "", isDigital,
                isLent, isRead, imagePath);
        i.putExtra(BOOK_TO_EDIT, bookToEdit);
        startActivity(i);
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }
}
