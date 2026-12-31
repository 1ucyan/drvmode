package com.haval.modebar;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/**
 * The steering wheel with the first letter of its effort: the letter stands in front, a little right of the middle and
 * below it, in full brightness, with a clear edge cut out of the wheel, which is fainter.
 */
final class LetterIcon {
    /** Of the size of the icon. */
    private static final float LETTER_X = 0.71f;
    private static final float BASELINE = 0.94f;
    private static final float LETTER_SIZE = 0.72f;
    private static final float EDGE = 0.23f;
    private static final float WHEEL = 0.62f;

    private final Paint letter = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge;
    private final Paint layer = new Paint();

    LetterIcon(Typeface font) {
        letter.setTextAlign(Paint.Align.CENTER);
        letter.setTypeface(font);
        letter.setFontVariationSettings("'wght' 900");
        edge = new Paint(letter);
        edge.setStyle(Paint.Style.FILL_AND_STROKE);
        edge.setStrokeJoin(Paint.Join.ROUND);
        edge.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    /** The icon has its bounds, its tint and its alpha; the letter gets the same alpha. */
    void draw(Canvas canvas, Drawable icon, String text, float x, float y, float size, int colour, int alpha) {
        float left = x - size / 2;
        float top = y - size / 2;
        letter.setTextSize(size * LETTER_SIZE);
        letter.setColor(colour);
        letter.setAlpha(alpha);
        edge.setTextSize(size * LETTER_SIZE);
        edge.setStrokeWidth(size * EDGE);
        layer.setAlpha(Math.round(255 * WHEEL));
        int saved = canvas.saveLayer(left - 2, top - 2, left + size + 2, top + size + 2, layer);
        icon.draw(canvas);
        canvas.drawText(text, left + size * LETTER_X, top + size * BASELINE, edge);
        canvas.restoreToCount(saved);
        canvas.drawText(text, left + size * LETTER_X, top + size * BASELINE, letter);
    }

    static String first(String word) {
        return word == null || word.isEmpty() ? null : word.substring(0, 1);
    }
}
