package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.util.Objects;

/** A button of the car functions: an icon, with dots for the steps of a heater or a word under it, or a number with a small mark. */
final class CarButtonView extends ImageView {
    private static final int DOTS = 3;
    /** Width to height of the word AUTO, in hundredths. */
    private static final int WIDEST = 296;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean hasNumber;
    private String number;
    /** Lit dots; -1: no dots. */
    private int level = -1;
    /** All the words that may stand under the icon, for one size of letters; null: this button has none. */
    private String[] words;
    private String word;

    CarButtonView(Context context) {
        super(context);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    void setNumber(String number) {
        hasNumber = true;
        if (!number.equals(this.number)) {
            this.number = number;
            invalidate();
        }
    }

    void setLevel(int level) {
        if (level != this.level) {
            this.level = level;
            invalidate();
        }
    }

    /** What the button is at, null when that is not known. */
    void setWord(String word, String[] words) {
        if (this.words == null || !Objects.equals(word, this.word)) {
            this.words = words;
            this.word = word;
            invalidate();
        }
    }

    String word() {
        return word;
    }

    String number() {
        return number;
    }

    int level() {
        return level;
    }

    /** The words AUTO, A/C and SYNC take the whole width of the button instead of the square of an icon. */
    void fitWord(int buttonWidth) {
        Drawable icon = getDrawable();
        if (icon != null && icon.getIntrinsicWidth() > icon.getIntrinsicHeight()) {
            // The longest word fills the button, the others have letters of the same height.
            int word = buttonWidth * 6 * icon.getIntrinsicWidth() * 100 / (7 * icon.getIntrinsicHeight() * WIDEST);
            int side = Math.max(1, (buttonWidth - word) / 2);
            setPadding(side, getPaddingTop(), side, getPaddingBottom());
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int icon = getHeight() - getPaddingTop() - getPaddingBottom();
        ColorStateList tint = getImageTintList();
        paint.setColor(tint == null ? Color.WHITE : tint.getDefaultColor());
        paint.setAlpha(getImageAlpha());
        if (hasNumber) {
            drawNumber(canvas, icon);
            return;
        }
        if (words != null && word != null) {
            drawWord(canvas, icon);
            return;
        }
        super.onDraw(canvas);
        if (level >= 0) {
            float radius = Math.max(1.5f, icon / 14f);
            float y = Math.min(getHeight() - radius - 1, getHeight() - getPaddingBottom() + radius * 2.4f);
            for (int i = 0; i < DOTS; i++) {
                paint.setAlpha(i < level ? ButtonRow.ALPHA_BRIGHT : ButtonRow.ALPHA_DIM / 2);
                canvas.drawCircle(getWidth() / 2f + (i - 1) * radius * 3.6f, y, radius, paint);
            }
        }
    }

    /** The icon a little smaller and higher, the word under it. */
    private void drawWord(Canvas canvas, int icon) {
        paint.setTextSize(icon * 0.62f);
        float wide = 0;
        for (String any : words) {
            wide = Math.max(wide, paint.measureText(any));
        }
        float room = getWidth() * 0.96f;
        if (wide > room) {
            paint.setTextSize(paint.getTextSize() * room / wide);
        }
        float letters = -paint.ascent() * 0.78f;
        float gap = icon * 0.14f;
        // The tails of the letters need a little room too.
        float size = Math.min(icon * 0.86f, getHeight() - letters - gap - paint.descent() - 1);
        float top = (getHeight() - letters - gap - size) / 2f;
        canvas.save();
        canvas.translate(getWidth() / 2f, top + size / 2);
        canvas.scale(size / icon, size / icon);
        canvas.translate(-getWidth() / 2f, -getHeight() / 2f);
        super.onDraw(canvas);
        canvas.restore();
        canvas.drawText(word, getWidth() / 2f, top + size + gap + letters, paint);
    }

    private void drawNumber(Canvas canvas, int icon) {
        paint.setTextSize(icon * 0.86f);
        float room = getWidth() * 0.94f;
        float wide = paint.measureText(number);
        if (wide > room) {
            paint.setTextSize(paint.getTextSize() * room / wide);
        }
        Drawable mark = getDrawable();
        float letters = -paint.ascent() * 0.78f;
        int size = mark == null ? 0 : Math.round(icon * 0.46f);
        float gap = mark == null ? 0 : icon * 0.16f;
        float top = (getHeight() - letters - gap - size) / 2f;
        canvas.drawText(number, getWidth() / 2f, top + letters, paint);
        if (mark != null) {
            int left = (getWidth() - size) / 2;
            int y = Math.round(top + letters + gap);
            canvas.save();
            canvas.translate(left, y);
            // The view has set the bounds and the tint; only the size is another one here.
            canvas.scale(size / (float) Math.max(1, mark.getBounds().width()),
                    size / (float) Math.max(1, mark.getBounds().height()));
            mark.draw(canvas);
            canvas.restore();
        }
    }
}
