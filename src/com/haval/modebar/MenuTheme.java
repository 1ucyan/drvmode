package com.haval.modebar;

import android.content.Context;

import java.util.function.Function;

/** The looks of the floating menu to choose from. Another one is a line here and a MenuSkin of its own. */
enum MenuTheme {
    STONES("stones", R.string.menu_theme_stones, StonesSkin::new);

    /** Goes into the settings. */
    final String number;
    final int title;
    private final Function<Context, MenuSkin> skin;

    MenuTheme(String number, int title, Function<Context, MenuSkin> skin) {
        this.number = number;
        this.title = title;
        this.skin = skin;
    }

    MenuSkin create(Context context) {
        return skin.apply(context);
    }

    static MenuTheme byNumber(String number) {
        for (MenuTheme theme : values()) {
            if (theme.number.equals(number)) {
                return theme;
            }
        }
        return STONES;
    }
}
