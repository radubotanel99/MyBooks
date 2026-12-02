package com.firstapp.app.helperclasses;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

/**
 * Blurred backgrounds, made once per screen and cached.
 *
 * Photos are always decoded downscaled (never blurred at full resolution). On API 31+ the
 * downscaled bitmap is shown with a RenderEffect blur; on older APIs it is shrunk further and
 * blurred once with a Java stack blur, then shown scaled up (which keeps it smooth).
 */
public final class BlurHelper {

    /** Blur radius of the backgrounds, in dp (mockups: blur(28px)). */
    public static final float BACKGROUND_BLUR_DP = 28f;

    /** Width the photo is decoded to before a RenderEffect blur (plenty for a blurred image). */
    private static final int RENDER_EFFECT_WIDTH = 360;
    /** Width of the bitmap blurred in Java on old APIs. */
    private static final int STACK_BLUR_WIDTH = 90;

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private BlurHelper() {}

    /** Shows the (light or dark) photo resource, blurred, in the image view. */
    public static void showBlurredResource(ImageView view, @DrawableRes int resId) {
        Context context = view.getContext();
        boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        String key = "res:" + resId + ":" + night + ":" + Build.VERSION.SDK_INT;
        Bitmap bitmap = CACHE.get(key);
        if (bitmap == null) {
            int width = useRenderEffect() ? RENDER_EFFECT_WIDTH : STACK_BLUR_WIDTH;
            bitmap = decodeResource(context.getResources(), resId, width);
            if (bitmap == null) return;
            if (!useRenderEffect()) {
                bitmap = stackBlur(bitmap, radiusForWidth(context, view, bitmap.getWidth()));
            }
            CACHE.put(key, bitmap);
        }
        show(view, bitmap);
    }

    /** Shows a cover file, blurred, in the image view. Returns the small decoded cover, or null. */
    @Nullable
    public static Bitmap showBlurredFile(ImageView view, String path) {
        if (path == null || path.isEmpty()) return null;
        String key = "file:" + path + ":" + Build.VERSION.SDK_INT;
        Bitmap bitmap = CACHE.get(key);
        if (bitmap == null) {
            Bitmap small = decodeFile(path, useRenderEffect() ? 200 : 60);
            if (small == null) return null;
            bitmap = useRenderEffect() ? small
                    : stackBlur(small, radiusForWidth(view.getContext(), view, small.getWidth()));
            CACHE.put(key, bitmap);
        }
        show(view, bitmap);
        return bitmap;
    }

    private static void show(ImageView view, Bitmap bitmap) {
        view.setImageBitmap(bitmap);
        if (useRenderEffect()) {
            applyRenderEffect(view);
        }
    }

    private static boolean useRenderEffect() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
    }

    @androidx.annotation.RequiresApi(api = Build.VERSION_CODES.S)
    private static void applyRenderEffect(ImageView view) {
        float px = BACKGROUND_BLUR_DP * view.getResources().getDisplayMetrics().density;
        view.setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP));
    }

    /** Blur radius in bitmap pixels so that, once scaled to the screen, it is about 28dp. */
    private static int radiusForWidth(Context context, ImageView view, int bitmapWidth) {
        int screenWidth = view.getWidth() > 0 ? view.getWidth()
                : context.getResources().getDisplayMetrics().widthPixels;
        float px = BACKGROUND_BLUR_DP * context.getResources().getDisplayMetrics().density;
        int radius = Math.round(px * bitmapWidth / (float) screenWidth);
        return Math.max(2, Math.min(radius, 30));
    }

    @Nullable
    public static Bitmap decodeResource(Resources res, @DrawableRes int resId, int targetWidth) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(res, resId, bounds);
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize(bounds.outWidth, targetWidth);
        opts.inScaled = false;
        Bitmap bitmap = BitmapFactory.decodeResource(res, resId, opts);
        return scaleToWidth(bitmap, targetWidth);
    }

    @Nullable
    public static Bitmap decodeFile(String path, int targetWidth) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize(bounds.outWidth, targetWidth);
        return scaleToWidth(BitmapFactory.decodeFile(path, opts), targetWidth);
    }

    private static int sampleSize(int width, int targetWidth) {
        int sample = 1;
        while (width / (sample * 2) >= targetWidth) {
            sample *= 2;
        }
        return sample;
    }

    @Nullable
    private static Bitmap scaleToWidth(@Nullable Bitmap bitmap, int targetWidth) {
        if (bitmap == null || bitmap.getWidth() <= targetWidth) return bitmap;
        int height = Math.max(1, Math.round(bitmap.getHeight() * targetWidth / (float) bitmap.getWidth()));
        Bitmap scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, height, true);
        if (scaled != bitmap) bitmap.recycle();
        return scaled;
    }

    /**
     * Stack blur (Mario Klingemann's algorithm) on a mutable ARGB copy of a small bitmap.
     * Cost is independent of the radius; keep the bitmap small.
     */
    public static Bitmap stackBlur(Bitmap source, int radius) {
        Bitmap bitmap = source.copy(Bitmap.Config.ARGB_8888, true);
        if (radius < 1) return bitmap;

        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] pix = new int[w * h];
        bitmap.getPixels(pix, 0, w, 0, 0, w, h);

        int wm = w - 1;
        int hm = h - 1;
        int wh = w * h;
        int div = radius + radius + 1;

        int[] r = new int[wh];
        int[] g = new int[wh];
        int[] b = new int[wh];
        int rsum, gsum, bsum, x, y, i, p, yp, yi, yw;
        int[] vmin = new int[Math.max(w, h)];

        int divsum = (div + 1) >> 1;
        divsum *= divsum;
        int[] dv = new int[256 * divsum];
        for (i = 0; i < 256 * divsum; i++) {
            dv[i] = (i / divsum);
        }

        yw = yi = 0;

        int[][] stack = new int[div][3];
        int stackpointer;
        int stackstart;
        int[] sir;
        int rbs;
        int r1 = radius + 1;
        int routsum, goutsum, boutsum;
        int rinsum, ginsum, binsum;

        for (y = 0; y < h; y++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            for (i = -radius; i <= radius; i++) {
                p = pix[yi + Math.min(wm, Math.max(i, 0))];
                sir = stack[i + radius];
                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);
                rbs = r1 - Math.abs(i);
                rsum += sir[0] * rbs;
                gsum += sir[1] * rbs;
                bsum += sir[2] * rbs;
                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }
            }
            stackpointer = radius;

            for (x = 0; x < w; x++) {
                r[yi] = dv[rsum];
                g[yi] = dv[gsum];
                b[yi] = dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (y == 0) {
                    vmin[x] = Math.min(x + radius + 1, wm);
                }
                p = pix[yw + vmin[x]];

                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[(stackpointer) % div];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi++;
            }
            yw += w;
        }
        for (x = 0; x < w; x++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            yp = -radius * w;
            for (i = -radius; i <= radius; i++) {
                yi = Math.max(0, yp) + x;

                sir = stack[i + radius];

                sir[0] = r[yi];
                sir[1] = g[yi];
                sir[2] = b[yi];

                rbs = r1 - Math.abs(i);

                rsum += r[yi] * rbs;
                gsum += g[yi] * rbs;
                bsum += b[yi] * rbs;

                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }

                if (i < hm) {
                    yp += w;
                }
            }
            yi = x;
            stackpointer = radius;
            for (y = 0; y < h; y++) {
                pix[yi] = (0xff000000 & pix[yi]) | (dv[rsum] << 16) | (dv[gsum] << 8) | dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (x == 0) {
                    vmin[y] = Math.min(y + r1, hm) * w;
                }
                p = x + vmin[y];

                sir[0] = r[p];
                sir[1] = g[p];
                sir[2] = b[p];

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi += w;
            }
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h);
        return bitmap;
    }
}
