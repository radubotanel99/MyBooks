package com.firstapp.app.views;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.firstapp.app.R;
import com.firstapp.app.objects.Book;
import com.squareup.picasso.Callback;
import com.squareup.picasso.Picasso;

import java.io.File;
import java.util.Locale;

/**
 * A book cover, shaped like a physical book: corners 4dp at the spine (left) and 8dp at the fore
 * edge (right), a darker 3dp spine line, and a drop shadow (elevation).
 *
 * Shows the real cover image (Picasso, fit + centerCrop) when the book has one, otherwise a
 * generated placeholder: a colour picked from the title, the title in Cormorant SemiBold (up to 3
 * lines, shrunk to fit) and the author in small uppercase Manrope at the bottom.
 */
public class BookCoverView extends AppCompatImageView {

    /** Placeholder backgrounds, picked deterministically from the title's hash. */
    private static final int[] PALETTE = {
            0xFF2F3F52, 0xFF8C5A3C, 0xFFB9433C, 0xFF4E6B3A,
            0xFF5E6A4A, 0xFF6B4E71, 0xFF3E5C5C, 0xFF7A5A2F
    };

    private static final int SHADOW_NORMAL = 0;
    private static final int SHADOW_STRONG = 1;
    private static final int SHADOW_NONE = 2;

    private final float density;
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private final Paint spinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint authorPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private float baseTitleSize;

    private String title = "";
    private String author = "";
    private boolean showPlaceholder = true;
    private StaticLayout titleLayout;
    private StaticLayout authorLayout;
    private int layoutWidth = -1;
    private int layoutHeight = -1;
    private String loadedPath;

    public BookCoverView(Context context) {
        this(context, null);
    }

    public BookCoverView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        int shadow = SHADOW_NORMAL;
        baseTitleSize = 17 * getResources().getDisplayMetrics().scaledDensity;
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.BookCoverView);
            shadow = a.getInt(R.styleable.BookCoverView_coverShadow, SHADOW_NORMAL);
            baseTitleSize = a.getDimension(R.styleable.BookCoverView_coverTitleSize, baseTitleSize);
            a.recycle();
        }
        setScaleType(ImageView.ScaleType.CENTER_CROP);

        spinePaint.setColor(ContextCompat.getColor(context, R.color.lp_cover_spine));
        int textColor = ContextCompat.getColor(context, R.color.lp_cover_text);
        titlePaint.setColor(textColor);
        authorPaint.setColor(textColor);
        authorPaint.setAlpha(217); // 85%
        if (!isInEditMode()) {
            Typeface serif = ResourcesCompat.getFont(context, R.font.cormorant_garamond_semibold);
            Typeface sans = ResourcesCompat.getFont(context, R.font.manrope_semibold);
            titlePaint.setTypeface(serif);
            authorPaint.setTypeface(sans);
        }
        authorPaint.setLetterSpacing(0.1f);

        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 6 * density);
            }
        });
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        float elevation;
        if (shadow == SHADOW_NONE) {
            elevation = 0;
        } else if (shadow == SHADOW_STRONG) {
            elevation = night ? 22 : 16;
        } else {
            elevation = night ? 12 : 8;
        }
        setElevation(elevation * density);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            int shadowColor = ContextCompat.getColor(context, R.color.lp_cover_shadow);
            setOutlineAmbientShadowColor(shadowColor);
            setOutlineSpotShadowColor(shadowColor);
        }
    }

    /** Shows the book's cover, or its placeholder when it has no (readable) image. */
    public void setBook(@Nullable Book book) {
        if (book == null) {
            setCover("", "", "");
            return;
        }
        setCover(book.getTitle(), book.getAuthor() != null ? book.getAuthor().getName() : "",
                book.getImagePath());
    }

    public void setCover(String title, String author, @Nullable String imagePath) {
        this.title = title == null ? "" : title;
        this.author = author == null ? "" : author;
        layoutWidth = -1;
        fillPaint.setColor(placeholderColor(this.title));
        setContentDescription(this.title);

        String path = imagePath == null ? "" : imagePath;
        if (path.equals(loadedPath) && !showPlaceholder) {
            return; // same image already shown
        }
        loadedPath = path;
        Picasso.get().cancelRequest(this);
        if (path.isEmpty() || isInEditMode() || !new File(path).exists()) {
            showPlaceholder = true;
            setImageDrawable(null);
            invalidate();
            return;
        }
        showPlaceholder = true; // until the image arrives
        setImageDrawable(null);
        Picasso.get().load(new File(path)).fit().centerCrop().into(this, new Callback() {
            @Override
            public void onSuccess() {
                showPlaceholder = false;
                invalidate();
            }

            @Override
            public void onError(Exception e) {
                showPlaceholder = true;
                setImageDrawable(null);
                invalidate();
            }
        });
    }

    /** Shows an already decoded image (e.g. a cover the user just picked). */
    public void setPickedImage(android.graphics.Bitmap bitmap) {
        Picasso.get().cancelRequest(this);
        loadedPath = null;
        showPlaceholder = bitmap == null;
        setImageBitmap(bitmap);
        invalidate();
    }

    /** The placeholder colour for a title (also used to tint the detail screen without a cover). */
    public static int placeholderColor(String title) {
        int hash = title == null ? 0 : title.hashCode();
        return PALETTE[Math.abs(hash % PALETTE.length)];
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float spineRadius = 4 * density * Math.max(1f, w / (104 * density));
        float edgeRadius = 8 * density * Math.max(1f, w / (104 * density));
        spineRadius = Math.min(spineRadius, 6 * density);
        edgeRadius = Math.min(edgeRadius, 10 * density);
        rect.set(0, 0, w, h);
        clipPath.reset();
        clipPath.addRoundRect(rect, new float[]{
                spineRadius, spineRadius, edgeRadius, edgeRadius,
                edgeRadius, edgeRadius, spineRadius, spineRadius}, Path.Direction.CW);
        layoutWidth = -1;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int save = canvas.save();
        canvas.clipPath(clipPath);
        if (showPlaceholder) {
            canvas.drawRect(rect, fillPaint);
            drawPlaceholderText(canvas);
        } else {
            super.onDraw(canvas);
        }
        // Spine: a darker 3dp line along the left edge.
        canvas.drawRect(0, 0, Math.max(2, 3 * density * Math.max(1f, getWidth() / (148 * density))),
                getHeight(), spinePaint);
        canvas.restoreToCount(save);
    }

    private void drawPlaceholderText(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float scale = w / (104 * density);
        int padH = Math.round(10 * density * scale);
        int padV = Math.round(12 * density * scale);
        int textWidth = Math.max(1, w - 2 * padH);
        if (layoutWidth != w || layoutHeight != h) {
            buildLayouts(textWidth, h - 2 * padV, scale);
            layoutWidth = w;
            layoutHeight = h;
        }
        canvas.save();
        canvas.translate(padH, padV);
        titleLayout.draw(canvas);
        canvas.restore();
        if (authorLayout != null) {
            canvas.save();
            canvas.translate(padH, h - padV - authorLayout.getHeight());
            authorLayout.draw(canvas);
            canvas.restore();
        }
    }

    private void buildLayouts(int width, int height, float scale) {
        String authorText = author.trim().toUpperCase(Locale.getDefault());
        authorLayout = null;
        int authorHeight = 0;
        if (!authorText.isEmpty()) {
            authorPaint.setTextSize(Math.max(8f, Math.min(9f * scale, 10f)) * density);
            authorLayout = makeLayout(authorText, authorPaint, width, 2, 1f);
            authorHeight = authorLayout.getHeight() + Math.round(6 * density);
        }
        // Title: shrink until it fits 3 lines in the space above the author.
        float size = baseTitleSize * scale;
        float min = 10 * getResources().getDisplayMetrics().scaledDensity * Math.min(1f, scale);
        int available = Math.max(1, height - authorHeight);
        while (true) {
            titlePaint.setTextSize(size);
            titleLayout = makeLayout(title, titlePaint, width, 3, 0.95f);
            boolean fits = titleLayout.getHeight() <= available
                    && !isEllipsized(titleLayout);
            if (fits || size <= min) break;
            size -= density;
        }
    }

    private static boolean isEllipsized(StaticLayout layout) {
        for (int i = 0; i < layout.getLineCount(); i++) {
            if (layout.getEllipsisCount(i) > 0) return true;
        }
        return false;
    }

    private static StaticLayout makeLayout(CharSequence text, TextPaint paint, int width, int maxLines,
                                           float spacingMult) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, spacingMult)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }

    @Override
    public void setBackgroundColor(int color) {
        // Covers draw their own background; ignore (keeps the shape consistent).
        if (color == Color.TRANSPARENT) super.setBackgroundColor(color);
    }
}
