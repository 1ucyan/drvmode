package com.haval.modebar;

import android.content.Context;

/** The six drive modes in the order of DriveMode; the one that is on is bright. */
final class ModeBarView extends ButtonRow {
    interface OnModeClick {
        void onModeClick(DriveMode mode);
    }

    ModeBarView(Context context, OnModeClick onClick) {
        super(context);
        for (DriveMode mode : DriveMode.values()) {
            addButton(mode.title, () -> onClick.onModeClick(mode));
        }
        setActive(null);
    }

    void setActive(DriveMode active) {
        for (DriveMode mode : DriveMode.values()) {
            button(mode.ordinal()).setSelected(mode == active);
            setBright(mode.ordinal(), mode == active);
        }
    }
}
