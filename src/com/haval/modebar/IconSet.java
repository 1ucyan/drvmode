package com.haval.modebar;

/** A set of icons for one row of buttons, as the settings screen shows it. */
interface IconSet {
    /** What the settings store. */
    String number();

    int title();

    /** One for each button of the row. */
    int[] icons();
}
