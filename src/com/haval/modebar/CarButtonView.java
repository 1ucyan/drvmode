package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.util.Objects;

/** A car function: an icon, with dots for the steps of a heater or a letter on it, or a number over a mark or a word. */
final class CarButtonView extends ImageView {
    private static final int DOTS = 3;
    /** Width to height of the longest word there has been, in hundredths. */
    private static final int WIDEST = 296;
    /** Of the word under a number, to the size of an icon. */
    private static final float MARK = 0.54f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean hasNumber;
    private String number;
    /** Under the number instead of the icon. */
    private String mark;
    /** Lit dots; -1: no dots. */
    private int level = -1;
    private final LetterIcon letters;
    private String letter;

    CarButtonView(Context context) {
        super(context);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        letters = new LetterIcon(context.getResources().getFont(R.font.nunito));
    }

    void setNumber(String number) {
        hasNumber = true;
        if (!number.equals(this.number)) {
            this.number = number;
            invalidate();
        }
    }

    void setMark(String mark) {
        this.mark = mark;
        invalidate();
    }

    String mark() {
        return mark;
    }

    void setLevel(int level) {
        if (level != this.level) {
            this.level = level;
            invalidate();
        }
    }

    /** The first letter of what the button is at, null when that is not known. */
    void setLetter(String letter) {
        if (!Objects.equals(letter, this.letter)) {
            this.letter = letter;
            invalidate();
        }
    }

    String letter() {
        return letter;
    }

    String number() {
        return number;
    }

    int level() {
        return level;
    }

    /** The words A/C and SYNC take the whole width of the button instead of the square of an icon. */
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
        Drawable wheel = getDrawable();
        if (letter != null && wheel != null) {
            // The view has set the tint and the alpha.
            int left = (getWidth() - icon) / 2;
            Rect bounds = wheel.copyBounds();
            wheel.setBounds(left, getPaddingTop(), left + icon, getPaddingTop() + icon);
            letters.draw(canvas, wheel, letter, left + icon / 2f, getPaddingTop() + icon / 2f, icon, paint.getColor(),
                    getImageAlpha());
            wheel.setBounds(bounds);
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

    private void drawNumber(Canvas canvas, int icon) {
        paint.setTextSize(icon * 0.86f);
        float room = getWidth() * 0.94f;
        float wide = paint.measureText(number);
        if (wide > room) {
            paint.setTextSize(paint.getTextSize() * room / wide);
        }
        Drawable picture = mark == null ? getDrawable() : null;
        boolean alone = mark == null && picture == null;
        float letters = -paint.ascent() * 0.78f;
        int size = alone ? 0 : Math.round(icon * 0.46f);
        float gap = alone ? 0 : icon * 0.16f;
        float top = (getHeight() - letters - gap - size) / 2f;
        canvas.drawText(number, getWidth() / 2f, top + letters, paint);
        if (mark != null) {
            paint.setTextSize(icon * MARK);
            canvas.drawText(mark, getWidth() / 2f, top + letters + gap + size * 0.78f, paint);
        } else if (picture != null) {
            int left = (getWidth() - size) / 2;
            int y = Math.round(top + letters + gap);
            canvas.save();
            canvas.translate(left, y);
            // The view has set the bounds and the tint; only the size is another one here.
            canvas.scale(size / (float) Math.max(1, picture.getBounds().width()),
                    size / (float) Math.max(1, picture.getBounds().height()));
            picture.draw(canvas);
            canvas.restore();
        }
    }
}
