package com.firstapp.app.helperclasses;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports books from either a ZIP made by {@link ZipExporter} (books.csv + images/) or a plain
 * CSV file. The format is detected from the file's first bytes, not from its name or MIME type.
 */
public class ZipImporter {
    private static final String TAG = "ZipImporter";
    private static final int PICK_IMPORT_FILE = 101;

    private final Activity activity;

    public ZipImporter(Activity activity) {
        this.activity = activity;
    }

    public void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/zip", "application/x-zip-compressed",
                "text/csv", "text/comma-separated-values", "text/plain"});
        activity.startActivityForResult(Intent.createChooser(intent, "Select a ZIP or CSV file"), PICK_IMPORT_FILE);
    }

    public void onActivityResult(Context context, int requestCode, int resultCode, Intent data) {
        if (requestCode == PICK_IMPORT_FILE && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                importFrom(context, uri);
            }
        }
    }

    private void importFrom(Context context, Uri uri) {
        File staging = new File(context.getCacheDir(), "import_staging");
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) {
                Log.e(TAG, "Input stream is null.");
                return;
            }
            BufferedInputStream in = new BufferedInputStream(raw);
            if (isZip(in)) {
                deleteRecursively(staging);
                staging.mkdirs();
                Map<String, File> images = new HashMap<>();
                byte[] csv = unpackZip(in, staging, images);
                if (csv == null) {
                    Toast.makeText(context, "This ZIP file has no books.csv in it.", Toast.LENGTH_LONG).show();
                    return;
                }
                readCsv(context, new ByteArrayInputStream(csv), images);
            } else {
                readCsv(context, in, Collections.emptyMap());
            }
        } catch (IOException e) {
            Log.e(TAG, "Import failed", e);
            Toast.makeText(context, "Error reading file.", Toast.LENGTH_SHORT).show();
        } finally {
            deleteRecursively(staging);
        }
    }

    private void readCsv(Context context, InputStream csv, Map<String, File> images) throws IOException {
        Reader reader = new InputStreamReader(csv, StandardCharsets.UTF_8);
        new CSVReaderHelper().readAndCheckCSVContent(reader, context, images);
    }

    private static boolean isZip(BufferedInputStream in) throws IOException {
        in.mark(4);
        byte[] magic = new byte[4];
        int read = 0;
        while (read < 4) {
            int n = in.read(magic, read, 4 - read);
            if (n < 0) break;
            read += n;
        }
        in.reset();
        return read == 4 && magic[0] == 'P' && magic[1] == 'K' && magic[2] == 3 && magic[3] == 4;
    }

    /**
     * Reads the whole ZIP: returns the bytes of books.csv (or of the first .csv found if there is
     * no books.csv), and saves every images/... entry into staging. Staged files get generated
     * names; entry names from the ZIP are only used as map keys, never as file paths.
     */
    private static byte[] unpackZip(InputStream in, File staging, Map<String, File> images) throws IOException {
        byte[] csv = null;
        boolean csvIsBooksCsv = false;
        int counter = 0;
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = normalizeEntryName(entry.getName());
                if (name.equalsIgnoreCase(ZipExporter.CSV_ENTRY)
                        || (!csvIsBooksCsv && csv == null && name.toLowerCase(Locale.ROOT).endsWith(".csv"))) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    CoverStore.copy(zip, bytes);
                    csv = bytes.toByteArray();
                    csvIsBooksCsv = name.equalsIgnoreCase(ZipExporter.CSV_ENTRY);
                } else if (name.startsWith(ZipExporter.IMAGES_FOLDER)) {
                    File staged = new File(staging, "img" + (counter++));
                    try (OutputStream out = new FileOutputStream(staged)) {
                        CoverStore.copy(zip, out);
                    }
                    images.put(name, staged);
                }
            }
        }
        return csv;
    }

    /** Zips made on Windows may use backslashes; the CSV refers to images as images/42.jpg. */
    static String normalizeEntryName(String name) {
        String normalized = name.replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private static void deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        file.delete();
    }
}
