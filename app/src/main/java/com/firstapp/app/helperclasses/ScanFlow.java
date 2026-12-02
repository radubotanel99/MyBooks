package com.firstapp.app.helperclasses;

import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.firstapp.app.R;
import com.firstapp.app.activities.AddBookActivity;
import com.firstapp.app.helperclasses.lookup.BookLookupCallback;
import com.firstapp.app.helperclasses.lookup.BookLookupOrchestrator;
import com.firstapp.app.objects.Book;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

/**
 * Scan an ISBN barcode, look the book up, and open the pre-filled book form. Formerly part of
 * ViewBooksActivity; works from any screen. Create it in the activity's onCreate (it registers
 * an Activity Result launcher). Cancel and all callbacks behave as before.
 */
public class ScanFlow {

    /** Intent extra (boolean) for AddBookActivity: the book comes from a barcode scan. */
    public static final String EXTRA_FROM_SCAN = "FROM_SCAN";

    private final AppCompatActivity activity;
    private final BookLookupOrchestrator lookupOrchestrator;
    private final ActivityResultLauncher<ScanOptions> barLauncher;
    private AlertDialog lookupDialog;
    private TextView lookupStatusTxt;

    public ScanFlow(AppCompatActivity activity) {
        this.activity = activity;
        lookupOrchestrator = new BookLookupOrchestrator(activity);
        barLauncher = activity.registerForActivityResult(new ScanContract(), result -> {
            if (result.getContents() == null) return;
            onIsbnScanned(result.getContents());
        });
        activity.getLifecycle().addObserver((LifecycleEventObserver) (source, event) -> {
            if (event == Lifecycle.Event.ON_DESTROY) {
                lookupOrchestrator.cancel();
                dismissLookupDialog();
            }
        });
    }

    public void start() {
        ScanOptions options = new ScanOptions();
        options.setPrompt(activity.getString(R.string.scan_prompt));
        options.setOrientationLocked(true);
        options.setCaptureActivity(CaptureAct.class);
        barLauncher.launch(options);
    }

    private void onIsbnScanned(String isbn) {
        showLookupDialog(isbn);
        lookupOrchestrator.lookup(isbn, message -> {
            if (lookupStatusTxt != null) lookupStatusTxt.setText(message);
        }, new BookLookupCallback() {
            @Override
            public void onBookFound(Book book) {
                dismissLookupDialog();
                Intent intent = new Intent(activity, AddBookActivity.class);
                intent.putExtra(GeneralConstants.BOOK_TO_EDIT, book);
                intent.putExtra(EXTRA_FROM_SCAN, true);
                activity.startActivity(intent);
            }

            @Override
            public void onNotFound() {
                dismissLookupDialog();
                if (activity.isFinishing()) return;
                new MaterialAlertDialogBuilder(activity)
                        .setMessage(R.string.lookup_not_found)
                        .setPositiveButton(R.string.action_ok, null)
                        .show();
            }
        });
    }

    /** Spinner + current step while a scanned ISBN is looked up; Cancel stops the lookup. */
    private void showLookupDialog(String isbn) {
        dismissLookupDialog();
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_lookup_progress, null);
        lookupStatusTxt = view.findViewById(R.id.idTxtLookupStatus);
        TextView isbnTxt = view.findViewById(R.id.idTxtLookupIsbn);
        isbnTxt.setText(activity.getString(R.string.lookup_isbn, isbn));
        View cancel = view.findViewById(R.id.idBtnLookupCancel);
        lookupDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.lookup_title)
                .setView(view)
                .setCancelable(false)
                .show();
        cancel.setOnClickListener(v -> {
            lookupOrchestrator.cancel();
            dismissLookupDialog();
        });
    }

    private void dismissLookupDialog() {
        if (lookupDialog != null && lookupDialog.isShowing()) lookupDialog.dismiss();
        lookupDialog = null;
        lookupStatusTxt = null;
    }
}
