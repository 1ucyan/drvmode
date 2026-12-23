package com.haval.modebar;

/**
 * The steering wheel buttons that can have actions of the user's own, and their codes in the
 * adapter's key events. The voice button (1005) is left out on purpose: the user keeps it for the car.
 */
enum WheelButton {
    MUTE(1006, "Mute", R.string.wheel_mute, Prefs.WHEEL_HOLD, Prefs.WHEEL_HOLD_APP),
    LIM(4002, "LIM", R.string.wheel_lim, "wheel_lim_hold", "wheel_lim_hold_app"),
    DISTANCE(4003, "Дистанция", R.string.wheel_distance, "wheel_distance_hold", "wheel_distance_hold_app"),
    STAR(1007, "Звёздочка", R.string.wheel_star, "wheel_star_hold", "wheel_star_hold_app");

    final int code;
    /** For the event log. */
    final String name;
    final int title;
    /** Settings with the WheelAction of a long press and with the package for WheelAction.APP. */
    final String hold;
    final String holdApp;

    WheelButton(int code, String name, int title, String hold, String holdApp) {
        this.code = code;
        this.name = name;
        this.title = title;
        this.hold = hold;
        this.holdApp = holdApp;
    }
}
