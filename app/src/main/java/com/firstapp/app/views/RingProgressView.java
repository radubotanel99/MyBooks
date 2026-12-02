package com.firstapp.app.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.firstapp.app.R;

/**
 * Ring chart for the Stats hero card: a {@code lp_glass_track} track, an {@code lp_accent_fill}
 * arc with round caps starting at 12 o'clock, and the percentage in the centre (Cormorant SemiBold).
 */
public class RingProgressView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();
    private float strokeWidth;
    /** Target progress, 0..1. */
    private float progress;
    /** Progress as currently drawn (animated towards {@link #progress}). */
    private float drawnProgress;
    private ValueAnimator animator;

    public RingProgressView(Context context) {
        this(context, null);
    }

    public RingProgressView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.RingProgressView);
        strokeWidth = a.getDimension(R.styleable.RingProgressView_ringStrokeWidth, 10 * density);
        a.recycle();

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokeWidth);
        trackPaint.setColor(ContextCompat.getColor(context, R.color.lp_glass_track));

        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(strokeWidth);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(ContextCompat.getColor(context, R.color.lp_accent_fill));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(ContextCompat.getColor(context, R.color.lp_on_background));
        textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 38,
                getResources().getDisplayMetrics()));
        Typeface typeface = isInEditMode() ? null
                : ResourcesCompat.getFont(context, R.font.cormorant_garamond_semibold);
        if (typeface != null) textPaint.setTypeface(typeface);
        textPaint.setFontFeatureSettings("lnum"); // lining figures, like the other numbers
    }

    /** Sets the progress (0..1); when {@code animate}, the ring grows from 0 (600ms, decelerate). */
    public void setProgress(float value, boolean animate) {
        progress = Math.max(0f, Math.min(1f, value));
        if (animator != null) animator.cancel();
        if (!animate) {
            drawnProgress = progress;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(0f, progress);
        animator.setDuration(600);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(va -> {
            drawnProgress = (float) va.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(),
                getHeight() - getPaddingTop() - getPaddingBottom());
        float half = strokeWidth / 2f;
        float left = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight() - size) / 2f;
        float top = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom() - size) / 2f;
        arcBounds.set(left + half, top + half, left + size - half, top + size - half);

        canvas.drawOval(arcBounds, trackPaint);
        if (drawnProgress > 0f) {
            canvas.drawArc(arcBounds, -90f, 360f * drawnProgress, false, progressPaint);
        }
        String label = Math.round(drawnProgress * 100) + "%";
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = arcBounds.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, arcBounds.centerX(), baseline, textPaint);
    }
}
