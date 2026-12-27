package com.haval.modebar;

import android.os.Build;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * What differs between the cars. Their head units run the same GWM firmware with the same keys: only the
 * drive modes there are and the sizes of the screen are different.
 */
enum CarModel {
    /** Also every car that is not known to be another one. */
    F7("Haval F7", 128, 1, DriveMode.NORMAL, DriveMode.SPORT, DriveMode.ECO, DriveMode.SNOW, DriveMode.SAND,
            DriveMode.OFF_ROAD),
    /**
     * Read from a car on 25.12.2026. Its expert mode, 16, is not here: the car turns it on with a setting of its
     * own, which changes the stability control and the transfer case too.
     */
    TANK_700("Tank 700", 144, 1.3f, DriveMode.NORMAL, DriveMode.SPORT, DriveMode.ECO, DriveMode.AUTO, DriveMode.SNOW,
            DriveMode.SAND, DriveMode.MUD);

    /** The number GWM gives the car: 134 is the Tank 700. */
    private static final String PROJECT = "persist.vendor.gwm.cfg.project.code";
    private static final String TANK_700_PROJECT = "134";
    private static final String TANK_MODEL = "TANK";

    /** Set by the tests. */
    static CarModel forced;
    private static CarModel found;

    final String title;
    /** Width of the side menu in px: car_left_navigation_bar_width of the car's SystemUI. */
    final int menuWidth;
    /**
     * How much larger the settings are drawn than on the F7. GWM's own texts on the Tank 700 are 1.13 to 1.36 times
     * as large, the clock on the status bar 1.31.
     */
    final float settingsScale;
    /** The modes that have a button, in the order of the buttons. */
    final List<DriveMode> modes;

    CarModel(String title, int menuWidth, float settingsScale, DriveMode... modes) {
        this.title = title;
        this.menuWidth = menuWidth;
        this.settingsScale = settingsScale;
        this.modes = Collections.unmodifiableList(Arrays.asList(modes));
    }

    static CarModel current() {
        if (forced != null) {
            return forced;
        }
        if (found == null) {
            found = of(project(), Build.MODEL);
        }
        return found;
    }

    /** The name of the model counts only where the number cannot be read: other Tanks may have it too. */
    static CarModel of(String project, String model) {
        boolean tank = project.isEmpty() ? TANK_MODEL.equals(model) : TANK_700_PROJECT.equals(project);
        return tank ? TANK_700 : F7;
    }

    /** What the choice was made by, for the diagnostics. */
    static String signs() {
        String project = project();
        return "проект " + (project.isEmpty() ? "не прочитан" : project) + ", модель " + Build.MODEL;
    }

    /** Empty when the property is not set or not open to apps. */
    private static String project() {
        try {
            return ((String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class).invoke(null, PROJECT, "")).trim();
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }
}
