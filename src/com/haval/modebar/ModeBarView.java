package com.haval.modebar;

import android.content.Context;
import java.util.List;

/** The drive modes of this car; the one that is on is bright. */
final class ModeBarView extends ButtonRow {
    interface OnModeClick {
        void onModeClick(DriveMode mode);
    }

    private final List<DriveMode> modes = CarModel.current().modes;

    ModeBarView(Context context, OnModeClick onClick) {
        super(context);
        for (DriveMode mode : modes) {
            addButton(mode.title, () -> onClick.onModeClick(mode));
        }
        setActive(null);
    }

    void setActive(DriveMode active) {
        for (int i = 0; i < modes.size(); i++) {
            button(i).setSelected(modes.get(i) == active);
            setBright(i, modes.get(i) == active);
        }
    }
}
