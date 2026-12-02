package com.firstapp.app.views;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.core.content.ContextCompat;

import com.firstapp.app.R;

import eightbitlab.com.blurview.BlurTarget;
import eightbitlab.com.blurview.BlurView;

/**
 * Frosted-glass panel: a FrameLayout that blurs the screen's background photo (BlurView), then
 * draws the translucent lp_glass fill and a 1dp lp_glass_stroke border with rounded corners.
 *
 * The photo must sit inside a {@link BlurTarget} with id {@code blur_target} in the same window,
 * and the panel itself must be outside that target. When there is no target (dialogs, sheets) or
 * {@code app:glassBlur="false"}, it is the lighter variant: fill and border only, no live blur.
 */
public class GlassPanel extends BlurView {

    /** Blur strength in BlurView units (pixels of the 4x downscaled snapshot). */
    private static final float BLUR_RADIUS = 16f;
    private static final float SCALE_FACTOR = 4f;

    private final GradientDrawable shape = new GradientDrawable();
    private boolean blur = true;
    private boolean blurSetUp = false;

    public GlassPanel(Context context) {
        this(context, null);
    }

    public GlassPanel(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassPanel(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float radius = getResources().getDimension(R.dimen.lp_radius_card);
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.GlassPanel, defStyleAttr, 0);
            radius = a.getDimension(R.styleable.GlassPanel_glassCornerRadius, radius);
            blur = a.getBoolean(R.styleable.GlassPanel_glassBlur, true);
            a.recycle();
        }
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setColor(ContextCompat.getColor(context, R.color.lp_glass));
        shape.setStroke(Math.max(1, Math.round(getResources().getDisplayMetrics().density)),
                ContextCompat.getColor(context, R.color.lp_glass_stroke));
        shape.setCornerRadius(radius);
        setBackground(shape);
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        setClipToOutline(true);
    }

    public void setCornerRadius(float radius) {
        shape.setCornerRadius(radius);
        invalidateOutline();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (blur && !blurSetUp && !isInEditMode()) {
            View target = getRootView().findViewById(R.id.blur_target);
            if (target instanceof BlurTarget && !isDescendantOf(target)) {
                setupWith((BlurTarget) target, SCALE_FACTOR, true).setBlurRadius(BLUR_RADIUS);
                blurSetUp = true;
            }
        }
    }

    private boolean isDescendantOf(View ancestor) {
        Object parent = getParent();
        while (parent instanceof View) {
            if (parent == ancestor) return true;
            parent = ((View) parent).getParent();
        }
        return false;
    }
}
