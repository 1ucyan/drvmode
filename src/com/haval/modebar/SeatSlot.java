package com.haval.modebar;

/**
 * The three places of the car's own seat memory and the codes that move the seat there.
 *
 * The same key of the car also saves the seat's place, with the codes 1, 2 and 3. They would write
 * over what the user has saved, so they are not here and nothing in the app sends them.
 */
enum SeatSlot {
    ONE("4", R.string.seat_one),
    TWO("5", R.string.seat_two),
    THREE("6", R.string.seat_three);

    final String recallCode;
    final int title;

    SeatSlot(String recallCode, int title) {
        this.recallCode = recallCode;
        this.title = title;
    }

    /** Name of the setting that shows or hides this button. */
    String shownKey() {
        return "seat_show_" + (ordinal() + 1);
    }
}
