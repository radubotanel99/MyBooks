package com.firstapp.app.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.firstapp.app.R;

/**
 * Vertical gradient over a background photo: lp_scrim_top at the top, nearly clear where the photo
 * should show, then lp_scrim_bottom so the text below always stays readable. The stops follow the
 * mockups; {@link #setPreset} picks Home (photo visible in the top ~45%) or Stats (top ~25%).
 */
public class ScrimView extends View {

    public static final int PRESET_HOME = 0;
    public static final int PRESET_STATS = 1;

    private final Paint paint = new Paint();
    private int preset = PRESET_HOME;

    public ScrimView(Context context) {
        super(context);
    }

    public ScrimView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setPreset(int preset) {
        this.preset = preset;
        updateShader(getHeight());
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateShader(h);
    }

    private void updateShader(int height) {
        if (height <= 0) return;
        int top = ContextCompat.getColor(getContext(), R.color.lp_scrim_top);
        int bottom = ContextCompat.getColor(getContext(), R.color.lp_scrim_bottom);
        int[] colors;
        float[] stops;
        if (preset == PRESET_STATS) {
            colors = new int[]{top, fade(top, 0.3f), fade(bottom, 0.75f), bottom};
            stops = new float[]{0f, 0.18f, 0.38f, 0.55f};
        } else {
            colors = new int[]{top, fade(top, 0.3f), fade(top, 0.25f), fade(bottom, 0.85f), bottom};
            stops = new float[]{0f, 0.24f, 0.40f, 0.60f, 0.74f};
        }
        paint.setShader(new LinearGradient(0, 0, 0, height, colors, stops, Shader.TileMode.CLAMP));
    }

    /** The colour with its own alpha multiplied by factor. */
    private static int fade(int color, float factor) {
        int alpha = Math.round((color >>> 24) * factor);
        return ColorUtils.setAlphaComponent(color, alpha);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}
