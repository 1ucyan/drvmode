package com.haval.modebar;

/**
 * The places of the driver's seat the car remembers, and the commands that move the seat there.
 *
 * The first three are the car's own seat memory. The same key of the car also saves the seat's place, with
 * the codes 1, 2 and 3. They would write over what the user has saved, so they are not here and nothing in
 * the app sends them. The fourth is the "rest" place of the car's I Space app: it has keys of its own and is
 * the only one this app saves (see Vehicle.saveRest).
 */
enum SeatSlot {
    ONE(Vehicle.KEY_SEAT, "4", R.string.seat_one),
    TWO(Vehicle.KEY_SEAT, "5", R.string.seat_two),
    THREE(Vehicle.KEY_SEAT, "6", R.string.seat_three),
    FOUR(Vehicle.KEY_REST, "2", R.string.seat_four);

    final String key;
    final String recallCode;
    final int title;

    SeatSlot(String key, String recallCode, int title) {
        this.key = key;
        this.recallCode = recallCode;
        this.title = title;
    }

    /** Name of the setting that shows or hides this button. */
    String shownKey() {
        return "seat_show_" + (ordinal() + 1);
    }

    /** The slot of the car's own seat memory with this recall code, or null. */
    static SeatSlot byCarCode(String code) {
        for (SeatSlot slot : values()) {
            if (slot != FOUR && slot.recallCode.equals(code)) {
                return slot;
            }
        }
        return null;
    }
}
