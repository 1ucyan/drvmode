package com.haval.modebar;

/**
 * The modes and the codes the cars use for them in car.drive_setting.drive_mode. No car has all of them:
 * CarModel says which.
 */
enum DriveMode {
    NORMAL("0", R.string.mode_normal),
    SPORT("1", R.string.mode_sport),
    ECO("2", R.string.mode_eco),
    SNOW("3", R.string.mode_snow),
    SAND("4", R.string.mode_sand),
    OFF_ROAD("6", R.string.mode_off_road),
    MUD("5", R.string.mode_mud),
    AUTO("8", R.string.mode_auto);

    final String code;
    final int title;

    DriveMode(String code, int title) {
        this.code = code;
        this.title = title;
    }

    /** Name of the setting that shows or hides this button. */
    String shownKey() {
        return "show_" + code;
    }

    /** Name of the setting that takes this mode into the round of the steering wheel button. */
    String wheelKey() {
        return "wheel_mode_" + code;
    }

    /** Null for codes that have no button on this car (the car also reports "404", "-1" and so on). */
    static DriveMode fromCode(String code) {
        for (DriveMode mode : CarModel.current().modes) {
            if (mode.code.equals(code)) {
                return mode;
            }
        }
        return null;
    }
}
