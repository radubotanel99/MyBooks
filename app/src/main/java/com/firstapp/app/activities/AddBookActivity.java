package com.firstapp.app.activities;

import static com.firstapp.app.helperclasses.GeneralConstants.BOOK_TO_EDIT;
import static com.firstapp.app.helperclasses.GeneralConstants.SELECT_CATEGORY;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.CoverStore;
import com.firstapp.app.helperclasses.ScanFlow;
import com.firstapp.app.objects.Book;
import com.firstapp.app.objects.Category;
import com.firstapp.app.views.AddCategorySheet;
import com.firstapp.app.views.BookCoverView;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;

/**
 * Add / edit form (mockups A-Add / AL-Add). Validation, the duplicate check and the save calls are
 * unchanged from the original screen; only the views were replaced.
 */
public class AddBookActivity extends AbstractActivity {

    private static final int PICK_IMAGE_REQUEST = 1;

    private EditText titleEdt, authorEdt, publisherEdt, descriptionEdt, copiesEdt, lentToEdt, numberOfPagesEdt;
    private MaterialAutoCompleteTextView categorySpn;
    private Chip digitalChk, lentChk, readChk;
    private EditText dateButton;
    private View lentToLayout;
    private BookCoverView bookImage;
    private Database db;
    private DatePickerDialog datePickerDialog;
    private boolean isEditMode = false;
    private Book bookToEdit;

    /** The image picked in this screen; only then is a cover file written. */
    private Bitmap pickedCover;
    /** The shelf shown before "New shelf…" was tapped, restored if the sheet is cancelled. */
    private String lastCategory = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_book);
        showBlurredBackground();

        initializeViews();
        initializeDatabase();
        initializeCategorySpinner();
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra(BOOK_TO_EDIT)) {
            isEditMode = true;
            bookToEdit = (Book) intent.getSerializableExtra(BOOK_TO_EDIT);
            fillFieldsForEditMode();
        }
        boolean existing = isEditMode && bookToEdit.getId() != 0;
        ((TextView) findViewById(R.id.add_title)).setText(
                existing ? R.string.add_book_title_edit : R.string.add_book_title_new);
        if (intent != null && intent.getBooleanExtra(ScanFlow.EXTRA_FROM_SCAN, false)) {
            findViewById(R.id.add_scan_banner).setVisibility(View.VISIBLE);
        }
        if (!isEditMode) refreshPlaceholder();

        setupAddBookButton();
        setupUploadButton();
        initDatePicker();
        initDateButton();
        lentCheckListener();
        findViewById(R.id.add_back).setOnClickListener(v -> finish());

        getSupportFragmentManager().setFragmentResultListener(AddCategorySheet.RESULT_KEY, this,
                (key, result) -> {
                    String name = result.getString(AddCategorySheet.RESULT_NAME, "");
                    initializeCategorySpinner();
                    lastCategory = name;
                    categorySpn.setText(name, false);
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // "New shelf…" was tapped but the sheet was closed without saving: restore the shelf.
        if (getString(R.string.field_new_shelf).contentEquals(categorySpn.getText())
                && getSupportFragmentManager().findFragmentByTag(AddCategorySheet.TAG) == null) {
            categorySpn.setText(lastCategory, false);
        }
    }

    private void fillFieldsForEditMode() {
        titleEdt.setText(bookToEdit.getTitle());
        authorEdt.setText(bookToEdit.getAuthor().getName());
        publisherEdt.setText(bookToEdit.getPublisher());
        descriptionEdt.setText(bookToEdit.getDescription());
        copiesEdt.setText(String.valueOf(bookToEdit.getCopies()));
        numberOfPagesEdt.setText(String.valueOf(bookToEdit.getPages()));
        digitalChk.setChecked(bookToEdit.isDigital());
        lentChk.setChecked(bookToEdit.isLent());
        readChk.setChecked(bookToEdit.isRead());

        lentToEdt.setText(bookToEdit.getLentTo());
        if (lentChk.isChecked()) {
            lentToLayout.setVisibility(View.VISIBLE);
        }

        if (null != bookToEdit.getCategory()) {
            String selectedCategory = bookToEdit.getCategory().getName();
            ArrayAdapter<?> adapter = (ArrayAdapter<?>) categorySpn.getAdapter();
            boolean known = false;
            for (int i = 0; i < adapter.getCount(); i++) {
                if (String.valueOf(adapter.getItem(i)).equals(selectedCategory)) known = true;
            }
            if (known) {
                lastCategory = selectedCategory;
                categorySpn.setText(selectedCategory, false);
            }
        }

        bookImage.setCover(bookToEdit.getTitle(), bookToEdit.getAuthor().getName(),
                bookToEdit.getImagePath());
    }

    private void initializeViews() {
        titleEdt = findViewById(R.id.idEdtTitle);
        authorEdt = findViewById(R.id.idEdtAuthor);
        publisherEdt = findViewById(R.id.idEdtPublisher);
        categorySpn = findViewById(R.id.idSpnCategory);
        descriptionEdt = findViewById(R.id.idEdtDescription);
        copiesEdt = findViewById(R.id.idEdtCopies);
        lentToEdt = findViewById(R.id.idEdtLentTo);
        lentToLayout = findViewById(R.id.idEdtLentToLayout);
        numberOfPagesEdt = findViewById(R.id.idEdtNumberOfPages);
        digitalChk = findViewById(R.id.idChkDigital);
        lentChk = findViewById(R.id.idChkLent);
        readChk = findViewById(R.id.idChkRead);
        dateButton = findViewById(R.id.datePickerButton);
        bookImage = findViewById(R.id.bookImage);

        // The placeholder cover follows the title and author until there is a real cover.
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { refreshPlaceholder(); }
        };
        titleEdt.addTextChangedListener(watcher);
        authorEdt.addTextChangedListener(watcher);
    }

    private void refreshPlaceholder() {
        if (pickedCover != null) return;
        String path = bookToEdit != null ? bookToEdit.getImagePath() : null;
        if (path != null && !path.isEmpty() && new java.io.File(path).exists()) return;
        bookImage.setCover(titleEdt.getText().toString(), authorEdt.getText().toString(), "");
    }

    private void lentCheckListener() {
        lentChk.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                lentToLayout.setVisibility(View.VISIBLE);
            } else {
                lentToEdt.setText("");
                lentToLayout.setVisibility(View.GONE);
            }
        });
    }

    private void initializeDatabase() {
        db = Database.getInstance(AddBookActivity.this);
    }

    private void initializeCategorySpinner() {
        ArrayList<Category> categories = db.allCategories();
        ArrayList<String> dropDownCategories = new ArrayList<>();
        for (Category cat : categories) {
            dropDownCategories.add(cat.getName());
        }
        String newShelf = getString(R.string.field_new_shelf);
        dropDownCategories.add(newShelf);

        int accent = ContextCompat.getColor(this, R.color.lp_accent);
        int normal = ContextCompat.getColor(this, R.color.lp_on_background);
        ArrayAdapter<String> arrayAdapter = new ArrayAdapter<String>(this, R.layout.item_dropdown, dropDownCategories) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                TextView row = (TextView) super.getView(position, convertView, parent);
                // "New shelf…" is an action, not a shelf: show it in the accent colour.
                row.setTextColor(newShelf.equals(getItem(position)) ? accent : normal);
                return row;
            }
        };
        categorySpn.setAdapter(arrayAdapter);
        categorySpn.setOnItemClickListener((parent, view, position, id) -> {
            String picked = String.valueOf(parent.getItemAtPosition(position));
            if (picked.equals(newShelf)) {
                categorySpn.setText(lastCategory, false);
                new AddCategorySheet().show(getSupportFragmentManager(), AddCategorySheet.TAG);
            } else {
                lastCategory = picked;
            }
        });
    }

    /** The chosen shelf, or SELECT_CATEGORY when none is chosen (as the old spinner returned). */
    private String selectedCategory() {
        String text = categorySpn.getText().toString();
        if (text.isEmpty() || text.equals(getString(R.string.field_new_shelf))) return SELECT_CATEGORY;
        return text;
    }

    private void setupAddBookButton() {
        View.OnClickListener save = v -> {
            if (isEditMode && bookToEdit.getId() != 0) {
                updateBook();
            } else {
                addBook();
            }
        };
        findViewById(R.id.idBtnAddBook).setOnClickListener(save);
        findViewById(R.id.add_save_top).setOnClickListener(save);
    }

    private void addBook() {
        String title = titleEdt.getText().toString();
        String author = authorEdt.getText().toString();
        String publisher = publisherEdt.getText().toString();
        String category = selectedCategory();
        String description = descriptionEdt.getText().toString();
        String publishedDate = dateButton.getText().toString();
        int copies = getIntFromEdtTxt(copiesEdt);
        String lentTo = lentToEdt.getText().toString();
        int numberOfPages = getIntFromEdtTxt(numberOfPagesEdt);
        boolean digital = digitalChk.isChecked();
        boolean lent = lentChk.isChecked();
        boolean read = readChk.isChecked();
        if (isInputInvalid(title, category, lent, lentTo)) {
            return;
        }

        if (db.getDuplicate(title, author, publisher, numberOfPages) != null) {
            Toast.makeText(AddBookActivity.this, R.string.add_book_duplicate, Toast.LENGTH_SHORT).show();
            return;
        }

        // A barcode lookup may already have downloaded a cover; a picked image replaces it.
        String imagePath = bookToEdit != null && bookToEdit.getImagePath() != null ? bookToEdit.getImagePath() : "";
        imagePath = applyPickedCover(imagePath);

        db.addNewBook(title, author, publisher, category, description, copies, lentTo, publishedDate, numberOfPages,
                    digital, lent, read, imagePath);
        Toast.makeText(AddBookActivity.this, R.string.add_book_added, Toast.LENGTH_SHORT).show();

        openAdministrationActivity();
        finish();
    }

    private void updateBook() {
        String title = titleEdt.getText().toString();
        String author = authorEdt.getText().toString();
        String publisher = publisherEdt.getText().toString();
        String category = selectedCategory();
        String description = descriptionEdt.getText().toString();
        String publishedDate = dateButton.getText().toString();
        String copies = copiesEdt.getText().toString();
        String lentTo = lentToEdt.getText().toString();
        int numberOfPages = getIntFromEdtTxt(numberOfPagesEdt);
        boolean digital = digitalChk.isChecked();
        boolean lent = lentChk.isChecked();
        boolean read = readChk.isChecked();

        if (isInputInvalid(title, category, lent, lentTo)) {
            return;
        }

        // Keep the existing cover file unless a new image was picked.
        String imagePath = bookToEdit.getImagePath() != null ? bookToEdit.getImagePath() : "";
        imagePath = applyPickedCover(imagePath);

        db.updateBook(bookToEdit.getId(), title, author, category, description, copies, lentTo, publisher, publishedDate,
                    numberOfPages, digital, lent, read, imagePath);
        Toast.makeText(AddBookActivity.this, R.string.add_book_updated, Toast.LENGTH_SHORT).show();

        // Back to the book's detail screen, which reloads it.
        finish();
    }

    private void setupUploadButton() {
        findViewById(R.id.uploadImageButton).setOnClickListener(v -> openGallery());
        bookImage.setOnClickListener(v -> openGallery());
    }

    private void openGallery() {
        Intent intent = new Intent();
        intent.setType("image/*");
        intent.setAction(Intent.ACTION_GET_CONTENT);
        startActivityForResult(Intent.createChooser(intent, getString(R.string.add_book_select_image)),
                PICK_IMAGE_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri imageUri = data.getData();
            try {
                Bitmap bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), imageUri);
                pickedCover = bitmap;
                bookImage.setPickedImage(bitmap);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    private int getIntFromEdtTxt(EditText editText) {
        int number;
        try {
            number = Integer.parseInt(editText.getText().toString());
        } catch (NumberFormatException e) {
            number = 1;
        }
        return number;
    }

    private boolean isInputInvalid(String title, String category, boolean lent, String lentTo) {
        if (title.isEmpty()) {
            Toast.makeText(AddBookActivity.this, R.string.add_book_enter_title, Toast.LENGTH_SHORT).show();
            return true;
        }
        if (category.isEmpty() || category.equals(SELECT_CATEGORY)) {
            Toast.makeText(AddBookActivity.this, R.string.add_book_enter_category, Toast.LENGTH_SHORT).show();
            return true;
        }
        if (lent && lentTo.equals("")) {
            Toast.makeText(AddBookActivity.this, R.string.add_book_enter_lent_to, Toast.LENGTH_SHORT).show();
            return true;
        }
        return false;
    }

    private void initDatePicker() {
        DatePickerDialog.OnDateSetListener dateSetListener = (datePicker, year, month, day) -> {
            month = month + 1;
            dateButton.setText(makeDateString(day, month, year));
        };

        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        int day = cal.get(Calendar.DAY_OF_MONTH);

        // Themed through android:datePickerDialogTheme (ThemeOverlay.Lamplight.Dialog).
        datePickerDialog = new DatePickerDialog(this, dateSetListener, year, month, day);
    }

    private String makeDateString(int day, int month, int year) {
        return getMonthFormat(month) + " " + day + " " + year;
    }

    private String getMonthFormat(int month) {
        switch (month) {
            case 1: return "JAN";
            case 2: return "FEB";
            case 3: return "MAR";
            case 4: return "APR";
            case 5: return "MAY";
            case 6: return "JUN";
            case 7: return "JUL";
            case 8: return "AUG";
            case 9: return "SEP";
            case 10: return "OCT";
            case 11: return "NOV";
            case 12: return "DEC";
            default: return "JAN";
        }
    }

    public void initDateButton() {
        if (isEditMode) {
            dateButton.setText(bookToEdit.getPublishedDate());
        } else {
            dateButton.setText(getTodaysDate());
        }
        dateButton.setOnClickListener(v -> datePickerDialog.show());
    }

    private String getTodaysDate() {
        Calendar cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        month = month + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        return makeDateString(day, month, year);
    }

    /**
     * If the user picked an image, saves it as a new cover file (unique name, JPEG), deletes the
     * cover it replaces and returns the new path. Otherwise returns currentPath unchanged.
     */
    private String applyPickedCover(String currentPath) {
        if (pickedCover == null) {
            return currentPath;
        }
        String newPath = CoverStore.saveBitmap(this, pickedCover);
        if (newPath.isEmpty()) {
            Toast.makeText(this, R.string.add_book_cover_failed, Toast.LENGTH_SHORT).show();
            return currentPath;
        }
        CoverStore.delete(this, currentPath);
        return newPath;
    }
}
