package com.firstapp.app.helperclasses;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Toast;

import com.firstapp.app.objects.Book;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.firstapp.app.helperclasses.GeneralConstants.*;

/**
 * Exports all books to Downloads/&lt;name&gt;.zip:
 * <pre>
 * books.csv          title,category,author,...,isRead,image   (UTF-8, "\n" line endings)
 * images/&lt;id&gt;.jpg   one cover per book that has one; the CSV's image column names it
 * </pre>
 * {@link ZipImporter} reads this format back (and also accepts a plain CSV).
 */
public class ZipExporter {

    private static final String TAG = "ZipExporter";
    public static final String CSV_ENTRY = "books.csv";
    public static final String IMAGES_FOLDER = "images/";

    public void exportToZip(Context context, String fileName, List<Book> books) {
        if (books == null || books.isEmpty()) {
            Toast.makeText(context, "No data to export.", Toast.LENGTH_SHORT).show();
            return;
        }

        Uri pendingUri = null;
        File legacyFile = null;
        try {
            OutputStream target;
            ContentResolver resolver = context.getContentResolver();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues contentValues = new ContentValues();
                contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName + ".zip");
                contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
                contentValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                pendingUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues);
                if (pendingUri == null) {
                    throw new IOException("Failed to create file");
                }
                target = resolver.openOutputStream(pendingUri);
                if (target == null) {
                    throw new IOException("Failed to open file");
                }
            } else {
                File exportDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!exportDir.exists()) {
                    exportDir.mkdirs();
                }
                legacyFile = new File(exportDir, fileName + ".zip");
                target = new FileOutputStream(legacyFile);
            }

            int covers;
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(target))) {
                covers = writeZip(zip, books);
            }
            Toast.makeText(context, "Exported " + books.size() + " books and " + covers
                    + " covers to the download folder.", Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Log.e(TAG, "Export failed", e);
            // Don't leave a half-written zip in Downloads.
            if (pendingUri != null) {
                context.getContentResolver().delete(pendingUri, null, null);
            }
            if (legacyFile != null) {
                legacyFile.delete();
            }
            Toast.makeText(context, "Error saving file.", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Writes one images/&lt;id&gt;.jpg entry per readable cover, then books.csv, whose image column
     * names only the covers that were actually written. Covers are encoded one at a time, so
     * memory use does not grow with the library. Returns the number of covers written.
     */
    private int writeZip(ZipOutputStream zip, List<Book> books) throws IOException {
        StringBuilder csv = new StringBuilder();
        csv.append(TextUtils.join(",", new String[]{TITLE, CATEGORY, AUTHOR, PUBLISHER, DESCRIPTION, LENT_TO,
                PUBLISHED_DATE, PAGE_COUNT, IS_DIGITAL, IS_LENT, IS_READ, IMAGE})).append("\n");

        int covers = 0;
        ByteArrayOutputStream cover = new ByteArrayOutputStream();
        for (Book book : books) {
            String imageName = "";
            cover.reset();
            if (CoverStore.writeAsJpeg(book.getImagePath(), cover)) {
                imageName = IMAGES_FOLDER + book.getId() + ".jpg";
                zip.putNextEntry(new ZipEntry(imageName));
                cover.writeTo(zip);
                zip.closeEntry();
                covers++;
            }

            csv.append(escapeCsvField(book.getTitle())).append(',')
                    .append(escapeCsvField(book.getCategory().getName())).append(',')
                    .append(escapeCsvField(book.getAuthor().getName())).append(',')
                    .append(escapeCsvField(book.getPublisher())).append(',')
                    .append(escapeCsvField(book.getDescription())).append(',')
                    .append(escapeCsvField(book.getLentTo())).append(',')
                    .append(escapeCsvField(book.getPublishedDate())).append(',')
                    .append(book.getPages()).append(',')
                    .append(book.isDigital() ? "1" : "0").append(',')
                    .append(book.isLent() ? "1" : "0").append(',')
                    .append(book.isRead() ? "1" : "0").append(',')
                    .append(imageName).append("\n");
        }

        zip.putNextEntry(new ZipEntry(CSV_ENTRY));
        zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        return covers;
    }

    /** RFC 4180: quote a field that contains a comma, quote or line break; double inner quotes. */
    static String escapeCsvField(String field) {
        if (field == null) {
            return "";
        }
        if (field.contains(",") || field.contains("\"") || field.contains("\n") || field.contains("\r")) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return field;
    }
}
