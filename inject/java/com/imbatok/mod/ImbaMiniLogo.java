package com.imbatok.mod;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Vector emblem for ImbaTok: continuous squircle badge with an electric-violet/blue
 * gradient and a crisp stylized note + lightning spark monogram.
 */
final class ImbaMiniLogo extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private final Path squircle = new Path();
    private final Path emblem = new Path();
    private final Path spark = new Path();
    private int tintColor;
    private boolean monochrome;

    ImbaMiniLogo(int tintColor, boolean monochrome) {
        this.tintColor = tintColor;
        this.monochrome = monochrome;
        fill.setStyle(Paint.Style.FILL);
        rim.setStyle(Paint.Style.STROKE);
        glyph.setStyle(Paint.Style.FILL);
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

        // Continuous rounded badge (squircle look)
        card.set(b.left + 1.5f * sx, b.top + 1.5f * sy, b.right - 1.5f * sx, b.bottom - 1.5f * sy);
        squircle.reset();
        squircle.addRoundRect(card, 6.5f * sx, 6.5f * sy, Path.Direction.CW);

        // Stylized ImbaTok musical wave + stem ("i" / note monogram, no play triangle)
        emblem.reset();
        emblem.moveTo(13.2f * sx, 5.2f * sy);
        emblem.lineTo(15.6f * sx, 5.2f * sy);
        emblem.quadTo(16.0f * sx, 8.2f * sy, 18.6f * sx, 9.0f * sy);
        emblem.lineTo(18.6f * sx, 11.4f * sy);
        emblem.quadTo(16.6f * sx, 11.2f * sy, 15.6f * sx, 10.2f * sy);
        emblem.lineTo(15.6f * sx, 14.3f * sy);
        emblem.cubicTo(15.6f * sx, 17.2f * sy, 13.3f * sx, 19.0f * sy, 10.5f * sx, 18.8f * sy);
        emblem.cubicTo(8.0f * sx, 18.6f * sy, 6.4f * sx, 16.5f * sy, 6.8f * sx, 14.0f * sy);
        emblem.cubicTo(7.1f * sx, 11.8f * sy, 9.1f * sx, 10.4f * sy, 11.3f * sx, 10.7f * sy);
        emblem.lineTo(11.3f * sx, 13.0f * sy);
        emblem.cubicTo(10.1f * sx, 12.8f * sy, 9.2f * sx, 13.6f * sy, 9.2f * sx, 14.7f * sy);
        emblem.cubicTo(9.2f * sx, 15.8f * sy, 10.1f * sx, 16.5f * sy, 11.2f * sx, 16.4f * sy);
        emblem.cubicTo(12.4f * sx, 16.3f * sy, 13.2f * sx, 15.4f * sy, 13.2f * sx, 14.1f * sy);
        emblem.close();

        // Crisp 4-point star spark above the note curve
        spark.reset();
        float cx = 8.8f * sx, cy = 7.4f * sy, r = 2.0f * sx;
        spark.moveTo(cx, cy - r);
        spark.quadTo(cx, cy, cx + r, cy);
        spark.quadTo(cx, cy, cx, cy + r);
        spark.quadTo(cx, cy, cx - r, cy);
        spark.quadTo(cx, cy, cx, cy - r);
        spark.close();

        if (!monochrome) {
            fill.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{0xFF7C5CFF, 0xFF3B82F6, 0xFFFF4FD8}, null, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(null);
            fill.setColor(tintColor);
        }
        rim.setStrokeWidth(Math.max(0.8f, 0.9f * sx));
        rim.setColor(monochrome ? 0x33FFFFFF : 0x66FFFFFF);
        int bgLum = (int) (Color.red(tintColor) * 0.299f + Color.green(tintColor) * 0.587f + Color.blue(tintColor) * 0.114f);
        glyph.setColor(monochrome ? (bgLum > 140 ? 0xFF10131C : 0xFFFFFFFF) : 0xFFFFFFFF);
    }

    @Override
    public void draw(Canvas canvas) {
        canvas.drawPath(squircle, fill);
        canvas.drawPath(squircle, rim);
        canvas.drawPath(emblem, glyph);
        canvas.drawPath(spark, glyph);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        rim.setAlpha(alpha);
        glyph.setAlpha(alpha);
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
