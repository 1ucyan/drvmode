package com.haval.modebar;

/** The seat icons: five sets that match those of the drive modes (see IconPack), then the user's own three. */
enum SeatPack implements IconSet {
    OUTLINE("01", R.string.pack_outline, R.drawable.ic_seat_01_1, R.drawable.ic_seat_01_2, R.drawable.ic_seat_01_3,
            R.drawable.ic_seat_01_4),
    SILHOUETTE("02", R.string.pack_silhouette,
            R.drawable.ic_seat_02_1, R.drawable.ic_seat_02_2, R.drawable.ic_seat_02_3,
            R.drawable.ic_seat_02_4),
    DIGITS("08", R.string.pack_digits, R.drawable.ic_seat_08_1, R.drawable.ic_seat_08_2, R.drawable.ic_seat_08_3,
            R.drawable.ic_seat_08_4),
    HEXAGONS("09", R.string.pack_hexagons, R.drawable.ic_seat_09_1, R.drawable.ic_seat_09_2, R.drawable.ic_seat_09_3,
            R.drawable.ic_seat_09_4),
    STROKES("10", R.string.pack_strokes, R.drawable.ic_seat_10_1, R.drawable.ic_seat_10_2, R.drawable.ic_seat_10_3,
            R.drawable.ic_seat_10_4),
    SEAT_LINES("s01", R.string.pack_seat_lines,
            R.drawable.ic_seat_s01_1, R.drawable.ic_seat_s01_2, R.drawable.ic_seat_s01_3,
            R.drawable.ic_seat_s01_4),
    SEAT_SOLID("s02", R.string.pack_seat_solid,
            R.drawable.ic_seat_s02_1, R.drawable.ic_seat_s02_2, R.drawable.ic_seat_s02_3,
            R.drawable.ic_seat_s02_4),
    SEAT_CIRCLE("s05", R.string.pack_seat_circle,
            R.drawable.ic_seat_s05_1, R.drawable.ic_seat_s05_2, R.drawable.ic_seat_s05_3,
            R.drawable.ic_seat_s05_4);

    final String number;
    private final int title;
    /** In the order of SeatSlot. */
    private final int[] icons;

    SeatPack(String number, int title, int... icons) {
        this.number = number;
        this.title = title;
        this.icons = icons;
    }

    @Override
    public String number() {
        return number;
    }

    @Override
    public int title() {
        return title;
    }

    @Override
    public int[] icons() {
        return icons;
    }

    int icon(SeatSlot slot) {
        return icons[slot.ordinal()];
    }

    static SeatPack byNumber(String number) {
        for (SeatPack pack : values()) {
            if (pack.number.equals(number)) {
                return pack;
            }
        }
        return SILHOUETTE;
    }
}
