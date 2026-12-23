package com.haval.modebar;

/** What a long or a double press of a steering wheel button can do besides the car's own work. */
enum WheelAction {
    NONE(R.string.wheel_none),
    CLIMATE(R.string.wheel_climate),
    NEXT_MODE(R.string.wheel_next_mode),
    CAMERA(R.string.wheel_camera),
    APP(R.string.wheel_app),
    ANDROID_SETTINGS(R.string.android_settings),
    SIDE_MENU(R.string.wheel_side_menu),
    HOME(R.string.wheel_home),
    BACK(R.string.wheel_back),
    PLAY_PAUSE(R.string.wheel_play_pause);

    final int title;

    WheelAction(int title) {
        this.title = title;
    }

    /** NONE for an absent or unknown name, as from a settings file of a newer version. */
    static WheelAction byName(String name) {
        for (WheelAction action : values()) {
            if (action.name().equals(name)) {
                return action;
            }
        }
        return NONE;
    }
}
