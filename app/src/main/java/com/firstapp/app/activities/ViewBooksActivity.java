package com.firstapp.app.activities;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Filter;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.CaptureAct;
import com.firstapp.app.helperclasses.FilterListener;
import com.firstapp.app.helperclasses.lookup.BookLookupCallback;
import com.firstapp.app.helperclasses.lookup.BookLookupOrchestrator;
import com.firstapp.app.objects.Book;
import com.firstapp.app.views.BookView;
import com.firstapp.app.views.FilterBottomSheet;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

public class ViewBooksActivity extends AbstractActivity implements FilterListener {

    private ArrayList<Book> booksArrayList;
    private Database db;
    private BookView bookView;
    private RecyclerView booksRV;
    private ImageButton addBookButton, scanBtn, filterButton;
    private BookLookupOrchestrator lookupOrchestrator;
    private AlertDialog lookupDialog;
    private TextView lookupStatusTxt;
    private EditText searchEditText;

    private boolean authorFilterIsChecked, categoryFilterIsChecked, readFilterIsChecked, lentFilterIsChecked,
            readRdBtnChecked, lentRdBtnChecked;
    private String authorSelected, categorySelected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_books);

        booksArrayList = new ArrayList<>();
        db = Database.getInstance(ViewBooksActivity.this);
        lookupOrchestrator = new BookLookupOrchestrator(this);
        booksArrayList = db.allBooks();
        bookView = new BookView(booksArrayList, ViewBooksActivity.this);
        booksRV = findViewById(R.id.idRVBooks);
        LinearLayoutManager linearLayoutManager = new LinearLayoutManager(ViewBooksActivity.this, RecyclerView.VERTICAL, false);
        booksRV.setLayoutManager(linearLayoutManager);
        booksRV.setAdapter(bookView);

        addBookButton = findViewById(R.id.addBookButton);
        addBookButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openAddBookActivity();
            }
        });

        scanBtn = findViewById(R.id.scanButton);
        scanBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                scanCode();
            }
        });


        searchEditText = findViewById(R.id.searchEditText);

        searchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterBooks(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        filterButton = findViewById(R.id.filterButton);

        filterButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Show the bottom sheet
                FilterBottomSheet bottomSheetFragment = new FilterBottomSheet(ViewBooksActivity.this, authorFilterIsChecked, categoryFilterIsChecked, readFilterIsChecked, lentFilterIsChecked,
                        readRdBtnChecked, lentRdBtnChecked, authorSelected, categorySelected);
                bottomSheetFragment.show(getSupportFragmentManager(), bottomSheetFragment.getTag());
            }
        });
    }

    private void filterBooks(String query) {
        String[] words = plainText(query).trim().split("\\s+");
        ArrayList<Book> filteredList = new ArrayList<>();

        for (Book book : booksArrayList) {
            String title = plainText(book.getTitle());
            boolean matches = true;
            for (String word : words) {
                if (!title.contains(word)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                filteredList.add(book);
            }
        }
        bookView = new BookView(filteredList, ViewBooksActivity.this);
        booksRV.setAdapter(bookView);
    }

    private static String plainText(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    public void openAddBookActivity() {
        Intent intent = new Intent(this, AddBookActivity.class);
        startActivity(intent);
    }

    private void scanCode() {
        ScanOptions options = new ScanOptions();
        options.setPrompt("Scan a book");
        options.setOrientationLocked(true);
        options.setCaptureActivity(CaptureAct.class);
        barLauncher.launch(options);
    }

    ActivityResultLauncher<ScanOptions> barLauncher = registerForActivityResult(new ScanContract(), result -> {
        if (result.getContents() == null) return;
        String isbn = result.getContents();
        showLookupDialog(isbn);
        lookupOrchestrator.lookup(isbn, message -> {
            if (lookupStatusTxt != null) lookupStatusTxt.setText(message);
        }, new BookLookupCallback() {
            @Override
            public void onBookFound(Book book) {
                dismissLookupDialog();
                Intent intent = new Intent(ViewBooksActivity.this, AddBookActivity.class);
                intent.putExtra("BOOK_TO_EDIT", book);
                startActivity(intent);
            }

            @Override
            public void onNotFound() {
                dismissLookupDialog();
                if (isFinishing()) return;
                new AlertDialog.Builder(ViewBooksActivity.this)
                        .setMessage("Sorry, we didn't find a book with that ISBN. You have to add the book manually.")
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    });

    /** Spinner + current step while a scanned ISBN is looked up; Cancel stops the lookup. */
    private void showLookupDialog(String isbn) {
        dismissLookupDialog();
        View view = getLayoutInflater().inflate(R.layout.dialog_lookup_progress, null);
        lookupStatusTxt = view.findViewById(R.id.idTxtLookupStatus);
        TextView isbnTxt = view.findViewById(R.id.idTxtLookupIsbn);
        isbnTxt.setText("ISBN " + isbn);
        lookupDialog = new AlertDialog.Builder(this)
                .setTitle("Looking up the book")
                .setView(view)
                .setNegativeButton("Cancel", (dialog, which) -> {
                    lookupOrchestrator.cancel();
                    lookupStatusTxt = null;
                })
                .setCancelable(false)
                .show();
    }

    private void dismissLookupDialog() {
        if (lookupDialog != null && lookupDialog.isShowing()) lookupDialog.dismiss();
        lookupDialog = null;
        lookupStatusTxt = null;
    }

    @Override
    protected void onDestroy() {
        lookupOrchestrator.cancel();
        dismissLookupDialog();
        super.onDestroy();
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

        booksArrayList = db.getFilteredBooks(authorFilterIsChecked, categoryFilterIsChecked, readFilterIsChecked, lentFilterIsChecked,
                readRdBtnChecked, lentRdBtnChecked, authorSelected, categorySelected);

        filterBooks(String.valueOf(searchEditText.getText()));
        if (authorFilterIsChecked || categoryFilterIsChecked || readFilterIsChecked || lentFilterIsChecked) {
            filterButton.setImageResource(R.drawable.filterapplied);
        } else {
            filterButton.setImageResource(R.drawable.filter);
        }
    }
}