package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.content.pm.PackageInfo; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;

/** Installed over 2.18, the last DrvMode F7: what the driver had set and seen is still there. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class FromOlderTest {
    V217Test w = new V217Test(); ModeBarTest t = w.t;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static SharedPreferences p() { return V217Test.p(); }
    /** @param over whether there was a version before this one */
    static void installed(boolean over) { Context c = RuntimeEnvironment.getApplication(); PackageInfo own = Shadows.shadowOf(c.getPackageManager()).getInternalMutablePackageInfo(c.getPackageName()); own.firstInstallTime = 1000; own.lastUpdateTime = over ? 2000 : 1000; }
    /** Every kind of setting 2.18 wrote, by its own names. */
    static void of218() {
        p().edit().putBoolean("visible", true).putBoolean("seat_visible", true).putInt("position", 500).putInt("seat_position", 100).putInt("light_position", 800).putInt("gap", 4).putInt("button_width", 90).putInt("icon_size", 55).putString("icon_pack", "08").putString("seat_icon_pack", "09").putBoolean("dark_icons", false).putBoolean("menu_button", false)
            .putBoolean(CarButton.LIGHT_LOW.shownKey(), true).putBoolean(CarButton.STEER.shownKey(), true).putBoolean(CarButton.TEMP_DRIVER.shownKey(), true).putBoolean(DriveMode.SNOW.shownKey(), false).putString(MenuButton.MUSIC.appKey(), "ru.maps").putString(MenuButton.CAR.longAppKey(), "com.gwm.radio").putString(MenuButton.HOME.longAppKey(), "ru.maps")
            .putString(Prefs.WHEEL_DOUBLE, "CLIMATE").putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>(Collections.singleton("ru.maps"))).putBoolean(Prefs.NAV_BUTTONS, true).putString(Prefs.NAV_DESIGN, "05").putBoolean(Prefs.UPDATE_CHECK, false).putString(Prefs.LAST_MODE, "SPORT").apply();
    }
    void start() throws Exception { ModeBarTest.allow(); t.start(); t.inset(60); t.settle(); }

    @Test public void everythingIsStillThere() throws Exception {
        installed(true); ModeBarTest.apps(); of218(); Map<String, Object> before = new HashMap<>(p().getAll()); start(); MainActivity a = V210Test.open(); for (int i = 0; i < 12; i++) ModeBarTest.tab(a, i); t.settle();
        for (Map.Entry<String, ?> one : before.entrySet()) if (!one.getKey().endsWith("position") && !one.getKey().equals(Prefs.LAST_MODE)) assertEquals(one.getKey(), one.getValue(), p().getAll().get(one.getKey())); for (String k : new String[] {"position", "seat_position", "light_position"}) assertFalse(k, p().contains(k));
        int modes = t.lp().width, seats = V27Test.seatParams(t).width, light = w.at(BarPrefs.LIGHT).width; assertEquals("the rows stand where they stood", (1920 - modes) / 2, ModeBarTest.x(t.lp()), 1); assertEquals((1920 - seats) / 10, ModeBarTest.x(V27Test.seatParams(t)), 1); assertEquals((1920 - light) * 4 / 5, ModeBarTest.x(w.at(BarPrefs.LIGHT)), 1);
        assertTrue("the cruise sign was there without being asked for", Prefs.flag(p(), Prefs.CRUISE_SHOW)); assertEquals("ru.maps", Prefs.menuLongApp(p(), MenuButton.HOME)); assertEquals(WheelAction.CLIMATE, Prefs.wheelAction(p(), Prefs.WHEEL_DOUBLE)); assertFalse("nothing new shows by itself", Prefs.flag(p(), Prefs.FLOAT_MENU) || Prefs.flag(p(), CarButton.BRAKE.shownKey()) || Prefs.flag(p(), Prefs.SEAT_COMFORT));
        assertTrue("nothing is sent to the car by an update", w.v.sets().isEmpty());
    }
    @Test public void theCruiseSign() throws Exception {
        installed(true); p().edit().putBoolean(Prefs.CRUISE_SHOW, false).apply(); start(); assertFalse("switched off stays off", Prefs.flag(p(), Prefs.CRUISE_SHOW)); SettingsFile.resetAll(t.s, p()); t.settle(); assertFalse("as after installing", Prefs.flag(p(), Prefs.CRUISE_SHOW));
    }
    @Test public void aFreshOne() throws Exception { installed(false); start(); assertFalse(Prefs.flag(p(), Prefs.CRUISE_SHOW)); assertTrue(p().getBoolean(Prefs.BAR_CLOSER, false)); }
    @Test public void theFileOfAnOlderVersion() throws Exception {
        installed(false); of218(); String file = SettingsFile.toJson(RuntimeEnvironment.getApplication(), p()).replace("\"OneTap\"", "\"DrvMode F7\""); p().edit().clear().apply(); start(); SettingsFile.fromJson(p(), file); t.settle(); assertEquals("ru.maps", p().getString(MenuButton.MUSIC.appKey(), null)); assertEquals((1920 - t.lp().width) / 2, ModeBarTest.x(t.lp()), 1);
    }
}
