package com.haval.modebar;

/**
 * The user's sets of navigation buttons (DrvMode-F7-Nav-01-02-05-08-10.zip). Sizes are those of the
 * sets' buttons_with_base.svg, in dp: every icon takes 48 x 48, the base is #081526 at 60 %.
 */
enum NavDesign {
    D01("01", R.string.nav_design_01, 58, 12, 61, 5, 29, Base.ROUND,
            R.drawable.ic_nav_01_back, R.drawable.ic_nav_01_home, R.drawable.ic_nav_01_recents),
    D02("02", R.string.nav_design_02, 58, 12, 61, 5, 9, Base.DIVIDED,
            R.drawable.ic_nav_02_back, R.drawable.ic_nav_02_home, R.drawable.ic_nav_02_recents),
    D05("05", R.string.nav_design_05, 58, 17, 61, 5, 29, Base.ROUND,
            R.drawable.ic_nav_05_back, R.drawable.ic_nav_05_home, R.drawable.ic_nav_05_recents),
    D08("08", R.string.nav_design_08, 48, 9, 68, 0, 8, Base.SLANTED,
            R.drawable.ic_nav_08_back, R.drawable.ic_nav_08_home, R.drawable.ic_nav_08_recents),
    D10("10", R.string.nav_design_10, 54, 21, 60, 3, 12, Base.FADING,
            R.drawable.ic_nav_10_back, R.drawable.ic_nav_10_home, R.drawable.ic_nav_10_recents);

    enum Base { ROUND, DIVIDED, SLANTED, FADING }

    static final int ICON = 48;
    /** Width of a slanted tile in set 08. */
    static final int TILE = 58;
    static final float TILE_SKEW = (float) Math.tan(Math.toRadians(-10));

    final String number;
    final int title;
    final int height;
    /** Left edge of the first icon. */
    final int padding;
    /** From one icon's left edge to the next one's. */
    final int pitch;
    final int iconTop;
    final int radius;
    final Base base;
    private final int back;
    private final int home;
    private final int recents;

    NavDesign(String number, int title, int height, int padding, int pitch, int iconTop, int radius,
            Base base, int back, int home, int recents) {
        this.number = number;
        this.title = title;
        this.height = height;
        this.padding = padding;
        this.pitch = pitch;
        this.iconTop = iconTop;
        this.radius = radius;
        this.base = base;
        this.back = back;
        this.home = home;
        this.recents = recents;
    }

    int width(int icons) {
        return icons == 0 ? 0 : 2 * padding + (icons - 1) * pitch + ICON;
    }

    int icon(NavItem item) {
        switch (item) {
            case BACK:
                return back;
            case HOME:
                return home;
            default:
                return recents;
        }
    }

    /** Set 10 unless another one was chosen. */
    static NavDesign byNumber(String number) {
        for (NavDesign design : values()) {
            if (design.number.equals(number)) {
                return design;
            }
        }
        return D10;
    }
}
