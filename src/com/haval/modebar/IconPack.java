package com.haval.modebar;

/** The user's sets of mode icons, numbered as in the archive they came in, and seat icons made to match. */
enum IconPack {
    OUTLINE("01", R.string.pack_outline,
            R.drawable.ic_drive_01_standard, R.drawable.ic_drive_01_sport, R.drawable.ic_drive_01_eco,
            R.drawable.ic_drive_01_snow, R.drawable.ic_drive_01_sand, R.drawable.ic_drive_01_offroad),
    SILHOUETTE("02", R.string.pack_silhouette,
            R.drawable.ic_drive_02_standard, R.drawable.ic_drive_02_sport, R.drawable.ic_drive_02_eco,
            R.drawable.ic_drive_02_snow, R.drawable.ic_drive_02_sand, R.drawable.ic_drive_02_offroad),
    LETTERS("08", R.string.pack_letters,
            R.drawable.ic_drive_08_standard, R.drawable.ic_drive_08_sport, R.drawable.ic_drive_08_eco,
            R.drawable.ic_drive_08_snow, R.drawable.ic_drive_08_sand, R.drawable.ic_drive_08_offroad),
    HEXAGONS("09", R.string.pack_hexagons,
            R.drawable.ic_drive_09_standard, R.drawable.ic_drive_09_sport, R.drawable.ic_drive_09_eco,
            R.drawable.ic_drive_09_snow, R.drawable.ic_drive_09_sand, R.drawable.ic_drive_09_offroad),
    STROKES("10", R.string.pack_strokes,
            R.drawable.ic_drive_10_standard, R.drawable.ic_drive_10_sport, R.drawable.ic_drive_10_eco,
            R.drawable.ic_drive_10_snow, R.drawable.ic_drive_10_sand, R.drawable.ic_drive_10_offroad);

    final String number;
    final int title;
    /** In the order of DriveMode. */
    private final int[] icons;
    /** In the order of SeatSlot. */
    private int[] seats;

    static {
        OUTLINE.seats = new int[] {R.drawable.ic_seat_01_1, R.drawable.ic_seat_01_2, R.drawable.ic_seat_01_3};
        SILHOUETTE.seats = new int[] {R.drawable.ic_seat_02_1, R.drawable.ic_seat_02_2, R.drawable.ic_seat_02_3};
        LETTERS.seats = new int[] {R.drawable.ic_seat_08_1, R.drawable.ic_seat_08_2, R.drawable.ic_seat_08_3};
        HEXAGONS.seats = new int[] {R.drawable.ic_seat_09_1, R.drawable.ic_seat_09_2, R.drawable.ic_seat_09_3};
        STROKES.seats = new int[] {R.drawable.ic_seat_10_1, R.drawable.ic_seat_10_2, R.drawable.ic_seat_10_3};
    }

    IconPack(String number, int title, int... icons) {
        this.number = number;
        this.title = title;
        this.icons = icons;
    }

    int icon(DriveMode mode) {
        return icons[mode.ordinal()];
    }

    int icon(SeatSlot slot) {
        return seats[slot.ordinal()];
    }

    /** The set's name beside the seat icons, where the letters are digits. */
    int seatTitle() {
        return this == LETTERS ? R.string.pack_digits : title;
    }

    static IconPack byNumber(String number) {
        for (IconPack pack : values()) {
            if (pack.number.equals(number)) {
                return pack;
            }
        }
        return SILHOUETTE;
    }
}
