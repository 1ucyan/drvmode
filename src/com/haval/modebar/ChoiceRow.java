package com.haval.modebar;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.Checkable;
import android.widget.CheckedTextView;
import android.widget.FrameLayout;

/** A row of a list of choices: the list marks the row, the row marks the text in it. */
public final class ChoiceRow extends FrameLayout implements Checkable {
    public ChoiceRow(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    private CheckedTextView text() {
        return findViewById(android.R.id.text1);
    }

    @Override
    public void setChecked(boolean checked) {
        text().setChecked(checked);
    }

    @Override
    public boolean isChecked() {
        return text().isChecked();
    }

    @Override
    public void toggle() {
        setChecked(!isChecked());
    }
}
