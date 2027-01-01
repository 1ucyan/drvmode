package com.haval.modebar;

import android.graphics.drawable.Drawable;

/** One thing on the floating menu: what it shows and what a tap does. How it looks is the theme's business. */
final class MenuItem {
    /** Where the thing belongs, for a theme to give it its place. */
    enum Role {
        /** The first page: "slot" is the number of its place. */
        STONE,
        /** On the pages behind the first one: the page's main thing and the others, number "slot" of "of". */
        CENTRE, AROUND,
        /** The page of apps: number "slot" of "of", all of one size, the more of them the smaller. */
        APP,
        /** A page of tall wheels. */
        WHEEL,
        /** One thing more under the wheels. */
        BELOW,
        /** The radio's search: the two halves of one stone, and the pause next to them. */
        SEEK_DOWN, SEEK_UP, PAUSE,
        /** The two halves of one button that is on every page, always in the same place. */
        BACK, HOME
    }

    enum Kind {
        /** A tap does it. */
        PLAIN,
        /** On or off. */
        SWITCH,
        /** Off, 1, 2, 3; the step is in the value, "0" for off. */
        LEVEL,
        /** Has a less and a more. */
        STEP,
        /** Rolled by a finger from "least" to "most"; the number under the mark is "number". */
        WHEEL,
        /** A free place. */
        EMPTY
    }

    /**
     * What the thing is about, for its colour; null for one that shows by its colour whether it is on. RADIO is what
     * is tuned in, STATION one of the user's: "on" is the one that is heard. DANGER is a protection that is off.
     */
    enum About { DRIVER, PASSENGER, MODES, APPS, PAGE, RADIO, STATION, DANGER }

    interface Tap {
        /** The direction is -1 for less, 1 for more, 0 for a plain tap. */
        void run(int direction);
    }

    interface Roll {
        void run(int number);
    }

    final Role role;
    final Kind kind;
    int slot;
    int of;
    About about;
    /** Null where the value says it all. */
    Drawable icon;
    /** The icon has colours of its own, as that of an app. */
    boolean ownColours;
    /** Stands on the icon in front of it, or null. */
    String letter;
    /** Lit dots under the icon in the place of a letter, -1 for none at all. */
    int dots = -1;
    /** A name under the icon or the number, or null. */
    String name;
    /** "21°", "3" or null. */
    String value;
    int least;
    int most;
    int number;
    /** Where the wheel stands on the screen: between two numbers while it is moving. */
    float turned;
    boolean on;
    /** The car takes it now; otherwise it is drawn faintly, but a tap still tells why not. */
    boolean ready = true;
    final Tap tap;
    Roll roll = number -> {};
    /** A STEP that goes through a list: arrows in the place of plus and minus. */
    boolean arrows;
    /** What a finger held on it does in the place of the tap, or null. */
    Runnable hold;

    MenuItem(Role role, Kind kind, Tap tap) {
        this.role = role;
        this.kind = kind;
        this.tap = tap;
    }
}
