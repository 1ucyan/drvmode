package com.haval.modebar;

/** The user's sets of mode icons, numbered as in the archive they came in. */
enum IconPack implements IconSet {
    OUTLINE("01", R.string.pack_outline,
            R.drawable.ic_drive_01_standard, R.drawable.ic_drive_01_sport, R.drawable.ic_drive_01_eco,
            R.drawable.ic_drive_01_snow, R.drawable.ic_drive_01_sand, R.drawable.ic_drive_01_offroad,
            R.drawable.ic_drive_01_mud, R.drawable.ic_drive_01_auto),
    SILHOUETTE("02", R.string.pack_silhouette,
            R.drawable.ic_drive_02_standard, R.drawable.ic_drive_02_sport, R.drawable.ic_drive_02_eco,
            R.drawable.ic_drive_02_snow, R.drawable.ic_drive_02_sand, R.drawable.ic_drive_02_offroad,
            R.drawable.ic_drive_02_mud, R.drawable.ic_drive_02_auto),
    LETTERS("08", R.string.pack_letters,
            R.drawable.ic_drive_08_standard, R.drawable.ic_drive_08_sport, R.drawable.ic_drive_08_eco,
            R.drawable.ic_drive_08_snow, R.drawable.ic_drive_08_sand, R.drawable.ic_drive_08_offroad,
            R.drawable.ic_drive_08_mud, R.drawable.ic_drive_08_auto),
    HEXAGONS("09", R.string.pack_hexagons,
            R.drawable.ic_drive_09_standard, R.drawable.ic_drive_09_sport, R.drawable.ic_drive_09_eco,
            R.drawable.ic_drive_09_snow, R.drawable.ic_drive_09_sand, R.drawable.ic_drive_09_offroad,
            R.drawable.ic_drive_09_mud, R.drawable.ic_drive_09_auto),
    STROKES("10", R.string.pack_strokes,
            R.drawable.ic_drive_10_standard, R.drawable.ic_drive_10_sport, R.drawable.ic_drive_10_eco,
            R.drawable.ic_drive_10_snow, R.drawable.ic_drive_10_sand, R.drawable.ic_drive_10_offroad,
            R.drawable.ic_drive_10_mud, R.drawable.ic_drive_10_auto);

    final String number;
    final int title;
    /** In the order of DriveMode. */
    private final int[] icons;

    IconPack(String number, int title, int... icons) {
        this.number = number;
        this.title = title;
        this.icons = icons;
    }

    int icon(DriveMode mode) {
        return icons[mode.ordinal()];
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
        return CarModel.current().modes.stream().mapToInt(this::icon).toArray();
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
