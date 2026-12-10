package com.imbatok.mod;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 24dp vector mini-logo for ImbaTok: a stylized prism / Play silhouette with an "I" & spark cutout,
 * adapting to both light and dark TikTok themes.
 */
final class ImbaMiniLogo extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cut = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path prism = new Path();
    private final Path letterI = new Path();
    private final Path spark = new Path();
    private int tintColor;
    private boolean monochrome;

    ImbaMiniLogo(int tintColor, boolean monochrome) {
        this.tintColor = tintColor;
        this.monochrome = monochrome;
        fill.setStyle(Paint.Style.FILL);
        cut.setStyle(Paint.Style.FILL);
    }

    void setTintColor(int color) {
        this.tintColor = color;
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) return;
        float sx = w / 24f;
        float sy = h / 24f;

        // Stylized rounded prism / play triangle
        prism.reset();
        prism.moveTo(4.5f * sx, 4.2f * sy);
        prism.quadTo(4.5f * sx, 2.2f * sy, 6.4f * sx, 3.1f * sy);
        prism.lineTo(19.8f * sx, 10.2f * sy);
        prism.quadTo(21.6f * sx, 11.2f * sy, 21.6f * sx, 12.0f * sy);
        prism.quadTo(21.6f * sx, 12.8f * sy, 19.8f * sx, 13.8f * sy);
        prism.lineTo(6.4f * sx, 20.9f * sy);
        prism.quadTo(4.5f * sx, 21.8f * sy, 4.5f * sx, 19.8f * sy);
        prism.close();

        // Inner stylized "I" / spark cutout
        letterI.reset();
        letterI.addRoundRect(8.4f * sx, 7.6f * sy, 10.6f * sx, 16.4f * sy, 1.1f * sx, 1.1f * sy, Path.Direction.CW);

        // Small 4-point spark beside the "I"
        spark.reset();
        float cx = 14.3f * sx, cy = 12.0f * sy, r = 2.4f * sx;
        spark.moveTo(cx, cy - r);
        spark.quadTo(cx, cy, cx + r, cy);
        spark.quadTo(cx, cy, cx, cy + r);
        spark.quadTo(cx, cy, cx - r, cy);
        spark.quadTo(cx, cy, cx, cy - r);
        spark.close();

        if (!monochrome) {
            fill.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{0xFF9C6BFF, 0xFFFF4FD8}, null, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(null);
            fill.setColor(tintColor);
        }
        int bgLum = (int) (Color.red(tintColor) * 0.299f + Color.green(tintColor) * 0.587f + Color.blue(tintColor) * 0.114f);
        cut.setColor(monochrome ? (bgLum > 128 ? 0xFF141218 : 0xFFFFFFFF) : 0xFFFFFFFF);
    }

    @Override
    public void draw(Canvas canvas) {
        canvas.drawPath(prism, fill);
        canvas.drawPath(letterI, cut);
        canvas.drawPath(spark, cut);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        cut.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
