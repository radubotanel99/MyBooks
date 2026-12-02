package com.firstapp.app.helperclasses;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Downloads a cover image and saves it as JPEG. Params: image URL, destination file path
 * (from {@link CoverStore#newCoverPath}). Use {@link CoverStore#download} rather than this directly.
 */
public class ImageDownloaderTask extends AsyncTask<String, Void, Boolean> {

    public interface Listener {
        /** Called on the main thread once the file is saved (true) or the download failed (false). */
        void onFinished(boolean success);
    }

    private static final String TAG = "ImageDownloaderTask";
    private static final int TIMEOUT_MS = 10000;

    private final Listener listener;

    public ImageDownloaderTask(Listener listener) {
        this.listener = listener;
    }

    @Override
    protected Boolean doInBackground(String... params) {
        if (params.length < 2) {
            return false;
        }
        String imageUrl = params[0];
        String targetPath = params[1];

        Bitmap bitmap;
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(imageUrl).openConnection();
            // The book form waits for this download, so never hang on a slow server.
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setDoInput(true);
            connection.connect();
            try (InputStream input = connection.getInputStream()) {
                bitmap = BitmapFactory.decodeStream(input);
            } finally {
                connection.disconnect();
            }
        } catch (IOException e) {
            Log.e(TAG, "Error downloading image: " + e.getMessage());
            return false;
        }
        if (bitmap == null) {
            Log.e(TAG, "Downloaded data is not an image: " + imageUrl);
            return false;
        }

        try (OutputStream out = new FileOutputStream(targetPath)) {
            CoverStore.writeJpeg(bitmap, out);
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Error saving image: " + e.getMessage());
            new File(targetPath).delete();
            return false;
        } finally {
            bitmap.recycle();
        }
    }

    @Override
    protected void onPostExecute(Boolean success) {
        if (success) {
            Log.d(TAG, "Image downloaded and saved successfully.");
        } else {
            Log.e(TAG, "Failed to download and save image.");
        }
        listener.onFinished(success);
    }
}
