package com.firstapp.app.helperclasses;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/**
 * Owns the cover image files under filesDir/books_Images/. New covers get a unique name
 * (UUID) and are stored as JPEG, so two books with the same title never share a file and
 * editing a title does not leave the old file behind.
 */
public final class CoverStore {

    private static final String TAG = "CoverStore";
    private static final String FOLDER = "books_Images";
    public static final int JPEG_QUALITY = 85;

    private CoverStore() {
    }

    public static File folder(Context context) {
        File dir = new File(context.getFilesDir(), FOLDER);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    /** A new, unused path for a cover file. Nothing is written yet. */
    public static String newCoverPath(Context context) {
        return new File(folder(context), UUID.randomUUID().toString() + ".jpg").getAbsolutePath();
    }

    /** Saves the bitmap as a new JPEG cover and returns its path, or "" if it could not be saved. */
    public static String saveBitmap(Context context, Bitmap bitmap) {
        if (bitmap == null) {
            return "";
        }
        String path = newCoverPath(context);
        try (OutputStream out = new FileOutputStream(path)) {
            if (writeJpeg(bitmap, out)) {
                return path;
            }
        } catch (IOException e) {
            Log.e(TAG, "Could not save cover", e);
        }
        new File(path).delete();
        return "";
    }

    public interface DownloadCallback {
        /** The saved cover's path, or "" if the download failed. Called on the main thread. */
        void onDownloaded(String path);
    }

    /**
     * Downloads the image at imageUrl in the background into a new cover file and calls back once
     * the file is complete, so nothing reads the cover before it exists. Call on the main thread.
     */
    public static void download(Context context, String imageUrl, DownloadCallback callback) {
        String path = newCoverPath(context);
        new ImageDownloaderTask(success -> callback.onDownloaded(success ? path : ""))
                .execute(imageUrl, path);
    }

    /**
     * Copies an image file (e.g. one unpacked from an import ZIP) into a new cover file and
     * returns its path, or "" on failure. The file is copied as-is, whatever its format.
     */
    public static String importFile(Context context, File source) {
        String path = newCoverPath(context);
        try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(path)) {
            copy(in, out);
            return path;
        } catch (IOException e) {
            Log.e(TAG, "Could not import cover " + source, e);
            new File(path).delete();
            return "";
        }
    }

    /**
     * Writes the cover at path to out as JPEG. JPEG files are copied byte for byte; other
     * formats (old PNG covers) are re-encoded. Returns false if the file is missing or unreadable.
     */
    public static boolean writeAsJpeg(String path, OutputStream out) throws IOException {
        if (path == null || path.isEmpty()) {
            return false;
        }
        File file = new File(path);
        if (!file.isFile()) {
            return false;
        }
        if (isJpeg(file)) {
            try (InputStream in = new FileInputStream(file)) {
                copy(in, out);
            }
            return true;
        }
        Bitmap bitmap = BitmapFactory.decodeFile(path);
        if (bitmap == null) {
            return false;
        }
        try {
            return writeJpeg(bitmap, out);
        } finally {
            bitmap.recycle();
        }
    }

    /** Deletes a cover file, but only if it lives in the covers folder. */
    public static void delete(Context context, String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        File file = new File(path);
        File parent = file.getParentFile();
        if (parent != null && parent.getAbsolutePath().equals(folder(context).getAbsolutePath())) {
            file.delete();
        }
    }

    /** JPEG has no transparency: draw on white so transparent areas don't turn black. */
    public static boolean writeJpeg(Bitmap bitmap, OutputStream out) {
        if (!bitmap.hasAlpha()) {
            return bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
        }
        Bitmap opaque = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(opaque);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(bitmap, 0, 0, null);
            return opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
        } finally {
            opaque.recycle();
        }
    }

    private static boolean isJpeg(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return in.read() == 0xFF && in.read() == 0xD8;
        }
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }
}
