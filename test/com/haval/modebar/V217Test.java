package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.view.*; import android.widget.*;
import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.17 adds: the climate, the heaters, the lights and the steering effort on the status bar. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V217Test {
    static final String H = "car.hvac.", LAMPS = "car.light_setting.headlight_switch", STEER = "car.drive_setting.steering_wheel_assist_mode", SEAT_HEAT = "car.comfort_setting.driver_seat_heating_level_nine";
    V27Test v = new V27Test(); ModeBarTest t = v.t;
    @Before public void up() { v.up(); for (String[] s : new String[][] {{"auto_enable", "0"}, {"driver_temperature", "21.0"}, {"pass_temperature", "20.5"}, {"front_defrost_enable", "0"}, {"front_windshield_heat", "0"}, {"rear_defrost_enable", "1"}, {"fan_speed", "2"}, {"ac_enable", "1"}, {"cycle_mode", "1"}, {"sync_enable", "0"}, {"power_mode", "1"}}) t.car.cache.put(H + s[0], s[1]); t.car.cache.put(LAMPS, "3"); t.car.cache.put(STEER, "0"); t.car.cache.put(SEAT_HEAT, "0"); }
    @After public void down() { v.down(); }
    static SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    static List<String> list(String... s) { return Arrays.asList(s); }
    void push(String key, String value) throws Exception { t.car.push(key, value); v.settle(); }
    void show(CarButton... buttons) { SharedPreferences.Editor e = p().edit(); for (CarButton b : buttons) e.putBoolean(b.shownKey(), true); e.apply(); t.settle(); }
    CarBar bar(BarPrefs row) { return ((Map<BarPrefs, CarBar>) ModeBarTest.get(t.s, "carBars")).get(row); }
    ButtonRow row(BarPrefs row) { return (ButtonRow) ModeBarTest.get(bar(row), "row"); }
    WindowManager.LayoutParams at(BarPrefs row) { return (WindowManager.LayoutParams) ModeBarTest.get(ModeBarTest.get(bar(row), "window"), "params"); }
    CarButtonView cell(CarButton b, int i) { int n = 0; for (CarButton x : CarButton.of(b.row)) { if (x == b) return (CarButtonView) row(b.row).button(n + i); n += x.icons.length; } throw new AssertionError(); }
    /** By the letter on the wheel. */
    String word(CarButton b) { String l = cell(b, 0).letter(); return l == null ? null : l.equals("Л") ? "Лёгкий" : l.equals("К") ? "Комфорт" : l.equals("С") ? "Спорт" : l; }
    boolean lit(CarButton b) { return cell(b, 0).getImageAlpha() == 255; }
    void tap(CarButton b, int i) { cell(b, i).performClick(); v.settle(); }
    void tap(CarButton b) { tap(b, 0); }
    void wait(int ms) { for (int i = 0; i < ms; i += 100) v.main(100); }

    @Test public void nothingUntilAskedFor() {
        t.start(); for (CarButton b : CarButton.values()) { if (b.row == null) continue; assertFalse(Prefs.flag(p(), b.shownKey())); assertEquals(b.name(), View.GONE, cell(b, 0).getVisibility()); assertNotNull(t.s.getDrawable(b.icon())); assertFalse(t.s.getString(b.title).isEmpty()); }
        for (BarPrefs row : new BarPrefs[] {BarPrefs.STEER, BarPrefs.CLIMATE, BarPrefs.HEAT, BarPrefs.LIGHT, BarPrefs.SOUND}) assertEquals(View.GONE, row(row).getVisibility()); int at = ModeBarTest.x(t.lp());
        show(CarButton.FRONT_HEAT); assertEquals(View.VISIBLE, row(BarPrefs.CLIMATE).getVisibility()); assertEquals("only that one", View.GONE, cell(CarButton.AUTO, 0).getVisibility()); assertEquals(View.GONE, row(BarPrefs.LIGHT).getVisibility()); assertEquals("the modes stay in place", at, ModeBarTest.x(t.lp()));
        Set<String> codes = new HashSet<>(); for (CarButton b : CarButton.values()) if (b.kind == CarButton.Kind.CHOICE) assertTrue("no two alike", codes.add(b.key + b.on));
    }
    @Test public void rowsStandInTurn() throws Exception {
        ModeBarTest.allow(); t.start(); t.inset(60); int one = t.lp().width / 6, end = ModeBarTest.x(t.lp()) + 6 * one; show(CarButton.STEER, CarButton.TEMP_DRIVER, CarButton.AUTO, CarButton.HEAT_WHEEL, CarButton.LIGHT_LOW, CarButton.LIGHT_AUTO);
        assertEquals("part of the modes' row", end, ModeBarTest.x(at(BarPrefs.STEER))); int wide = one; assertEquals("as wide as the others", wide, at(BarPrefs.STEER).width); int near = V27Test.near(one), climate = 4 * one - 2 * Math.round(one / 6f); assertEquals(end + wide + near, ModeBarTest.x(at(BarPrefs.CLIMATE))); assertEquals("a temperature takes three, the outer two nearer", climate, at(BarPrefs.CLIMATE).width); assertEquals(end + wide + climate + 2 * near, ModeBarTest.x(at(BarPrefs.HEAT))); assertEquals(end + wide + climate + one + 3 * near, ModeBarTest.x(at(BarPrefs.LIGHT)));
        assertEquals("the cruise after them all", end + wide + climate + 3 * one + 3 * near + one / 2, ModeBarTest.x(V211Test.cruiseAt(t)));
        p().edit().putInt(BarPrefs.CLIMATE.indent, 0).putInt(BarPrefs.CLIMATE.iconSize, 80).apply(); t.settle(); assertEquals("right behind", end + wide, ModeBarTest.x(at(BarPrefs.CLIMATE))); assertEquals("its own size", 60 * 80 / 100, 60 - 2 * cell(CarButton.TEMP_DRIVER, 0).getPaddingTop()); assertEquals(30, 60 - 2 * cell(CarButton.HEAT_WHEEL, 0).getPaddingTop());
        BarPrefs.saveOrder(p(), Arrays.asList(BarPrefs.LIGHT, BarPrefs.CLIMATE, BarPrefs.MODES)); t.settle(); int start = BarPrefs.barStart(t.s, p()); assertEquals("the first one starts at the button of the side menu", start + one, ModeBarTest.x(at(BarPrefs.LIGHT))); assertEquals(start + one + at(BarPrefs.LIGHT).width, ModeBarTest.x(at(BarPrefs.CLIMATE))); assertEquals(ModeBarTest.x(at(BarPrefs.CLIMATE)) + climate + near, ModeBarTest.x(t.lp())); assertEquals(ModeBarTest.x(t.lp()) + t.lp().width, ModeBarTest.x(at(BarPrefs.STEER))); assertEquals("not named, so last", ModeBarTest.x(at(BarPrefs.STEER)) + one + near, ModeBarTest.x(at(BarPrefs.HEAT)));
        p().edit().putInt("indent", 5000).apply(); t.settle(); for (BarPrefs b : BarPrefs.values()) { BarPrefs.Layout l = b.measure(t.s, p(), 1920); assertTrue(b.name(), l.left >= 128 && l.left + l.width <= 1920); } assertTrue("the spaces give way", ModeBarTest.x(at(BarPrefs.HEAT)) > ModeBarTest.x(at(BarPrefs.STEER)));
    }
    @Test public void hidesLikeTheOthers() throws Exception {
        t.start(); show(CarButton.LIGHT_LOW, CarButton.STEER); View l = row(BarPrefs.LIGHT), s = row(BarPrefs.STEER); push(ModeBarTest.CAM, "1"); assertEquals(View.GONE, l.getVisibility()); assertEquals(View.GONE, s.getVisibility()); push(ModeBarTest.CAM, "0"); assertEquals(View.VISIBLE, l.getVisibility());
        t.inset(60); t.inset(0); t.settle(); assertEquals(View.GONE, l.getVisibility()); p().edit().putBoolean(BarPrefs.LIGHT.hideFullscreen, false).apply(); t.settle(); assertEquals(View.VISIBLE, l.getVisibility()); assertEquals(View.GONE, s.getVisibility()); t.inset(60); t.shade(true); assertEquals(View.GONE, l.getVisibility()); t.shade(false);
        p().edit().putBoolean(BarPrefs.LIGHT.visible, false).apply(); t.settle(); assertEquals(View.GONE, l.getVisibility()); assertEquals(View.VISIBLE, s.getVisibility()); p().edit().putBoolean("dark_icons", true).apply(); t.settle(); assertEquals(0xFF000000, cell(CarButton.STEER, 0).getImageTintList().getDefaultColor()); assertEquals(0xFFFFFFFF, cell(CarButton.LIGHT_LOW, 0).getImageTintList().getDefaultColor());
    }
    @Test public void temperature() throws Exception {
        t.start(); show(CarButton.TEMP_DRIVER, CarButton.TEMP_PASSENGER); assertEquals("21", cell(CarButton.TEMP_DRIVER, 1).number()); assertEquals("20.5", cell(CarButton.TEMP_PASSENGER, 1).number());
        tap(CarButton.TEMP_DRIVER, 2); assertEquals(list(H + "driver_temperature_stepless=21.5"), v.sets()); assertEquals("at once", "21.5", cell(CarButton.TEMP_DRIVER, 1).number()); tap(CarButton.TEMP_DRIVER, 2); assertEquals("counted from what was asked for", list(H + "driver_temperature_stepless=22.0"), v.sets()); push(H + "driver_temperature", "21.5"); assertEquals("a late answer to the first tap", "22", cell(CarButton.TEMP_DRIVER, 1).number()); push(H + "driver_temperature", "22.0"); ShadowToast.reset(); wait(5000); assertNull(ShadowToast.getLatestToast());
        tap(CarButton.TEMP_PASSENGER, 0); assertEquals(list(H + "passenger_temperature_stepless=20.0"), v.sets()); wait(4100); assertEquals("not confirmed", "20.5", cell(CarButton.TEMP_PASSENGER, 1).number()); assertEquals("Машина не подтвердила «Температура пассажира»", V27Test.toast());
        push(H + "driver_temperature", "32.0"); tap(CarButton.TEMP_DRIVER, 2); assertTrue("the top", v.sets().isEmpty()); push(H + "driver_temperature", "32.5"); tap(CarButton.TEMP_DRIVER, 2); assertTrue(v.sets().isEmpty()); tap(CarButton.TEMP_DRIVER, 0); assertEquals(list(H + "driver_temperature_stepless=32.0"), v.sets()); push(H + "driver_temperature", "32.0"); push(H + "driver_temperature", "16.0"); tap(CarButton.TEMP_DRIVER, 0); assertTrue("the bottom", v.sets().isEmpty());
        tap(CarButton.TEMP_DRIVER, 1); assertTrue("the number is no button", v.sets().isEmpty());
    }
    @Test public void fan() throws Exception { t.start(); show(CarButton.FAN); tap(CarButton.FAN, 2); assertEquals(list(H + "fan_speed_stepless=3"), v.sets()); push(H + "fan_speed", "3"); push(H + "fan_speed", "7"); tap(CarButton.FAN, 2); assertTrue(v.sets().isEmpty()); push(H + "fan_speed", "1"); tap(CarButton.FAN, 0); assertTrue("off is another button's work", v.sets().isEmpty()); push(H + "fan_speed", "0"); tap(CarButton.FAN, 0); assertTrue(v.sets().isEmpty()); tap(CarButton.FAN, 2); assertEquals(list(H + "fan_speed_stepless=1"), v.sets()); }
    @Test public void switches() throws Exception {
        t.start(); show(CarButton.AUTO, CarButton.FRONT_BLOW, CarButton.FRONT_HEAT, CarButton.REAR_HEAT, CarButton.RECIRCULATION); assertFalse(lit(CarButton.AUTO)); assertTrue(lit(CarButton.REAR_HEAT)); assertFalse("air from outside", lit(CarButton.RECIRCULATION));
        tap(CarButton.AUTO); assertTrue(lit(CarButton.AUTO)); tap(CarButton.AUTO); assertEquals("never switched off by us", list(H + "auto_enable=1"), v.sets()); assertTrue(V27Test.toast().startsWith("Авто уже включён")); push(H + "auto_enable", "0"); assertFalse("the car has", lit(CarButton.AUTO));
        tap(CarButton.FRONT_BLOW); tap(CarButton.FRONT_BLOW); tap(CarButton.FRONT_HEAT); tap(CarButton.REAR_HEAT); tap(CarButton.RECIRCULATION); assertEquals(list(H + "front_defrost_enable=1", H + "front_defrost_enable=0", H + "front_windshield_heat=1", H + "rear_defrost_enable=0", H + "cycle_mode=0"), v.sets()); assertTrue(lit(CarButton.RECIRCULATION)); assertFalse(lit(CarButton.REAR_HEAT)); tap(CarButton.RECIRCULATION); assertEquals(list(H + "cycle_mode=1"), v.sets());
        push(H + "front_windshield_heat", "-1"); tap(CarButton.FRONT_HEAT); assertTrue(v.sets().isEmpty()); assertEquals("«Обогрев лобового стекла»: в этой машине такого нет", V27Test.toast());
    }
    @Test public void heaters() throws Exception {
        t.start(); show(CarButton.HEAT_DRIVER, CarButton.HEAT_WHEEL); CarButtonView c = cell(CarButton.HEAT_DRIVER, 0); assertEquals(0, c.level()); assertFalse(lit(CarButton.HEAT_DRIVER)); for (int i = 1; i <= 4; i++) { tap(CarButton.HEAT_DRIVER); assertEquals(i % 4, c.level()); assertEquals(i < 4, lit(CarButton.HEAT_DRIVER)); } assertEquals(list(SEAT_HEAT + "=1", SEAT_HEAT + "=2", SEAT_HEAT + "=3", SEAT_HEAT + "=0"), v.sets());
        tap(CarButton.HEAT_WHEEL); assertEquals("not told yet: on", list("car.basic.steer_wheel_heating_enable=1"), v.sets()); assertEquals("no dots", -1, cell(CarButton.HEAT_WHEEL, 0).level());
    }
    @Test public void lampsAndSteering() throws Exception {
        t.start(); CarButton[] lamps = {CarButton.LIGHT_OFF, CarButton.LIGHT_POSITION, CarButton.LIGHT_LOW, CarButton.LIGHT_AUTO}; CarButton steer = CarButton.STEER; show(lamps); show(steer); assertTrue(lit(CarButton.LIGHT_AUTO)); assertTrue(lit(steer)); assertEquals("Комфорт", word(steer));
        for (int i = 0; i < 4; i++) { tap(lamps[i]); assertEquals(list(LAMPS + "=" + i), v.sets()); for (int k = 0; k < 4; k++) assertEquals(i == k, lit(lamps[k])); } String[] names = {"Спорт", "Лёгкий", "Комфорт"}; for (int i = 0; i < 3; i++) { tap(steer); assertEquals(list(STEER + "=" + new int[] {1, 2, 0}[i]), v.sets()); assertEquals("Усилие руля: " + names[i], V27Test.toast()); assertEquals(names[i], word(steer)); assertTrue(lit(steer)); }
        push(STEER, "-1"); assertFalse(lit(steer)); tap(steer); assertTrue(v.sets().isEmpty());
        push(LAMPS, "1"); assertTrue("changed on the car's screen", lit(CarButton.LIGHT_POSITION)); assertFalse(lit(CarButton.LIGHT_AUTO));
    }
    @Test public void steeringGoesRoundWhateverTheCarTells() throws Exception {
        t.start(); CarButton steer = CarButton.STEER; show(steer); t.car.carObeys = false; ShadowToast.reset(); int[] turn = {1, 2, 0, 1, 2}; for (int i = 0; i < 5; i++) { tap(steer); assertEquals("the old value all the time", list(STEER + "=" + turn[i]), v.sets()); push(STEER, "0"); wait(4500); assertEquals(new String[] {"Комфорт", "Спорт", "Лёгкий"}[turn[i]], word(steer)); assertTrue(V27Test.toast(), V27Test.toast().startsWith("Усилие руля: ")); }
        for (int i : new int[] {0, 1, 2}) { tap(steer); assertEquals("quick taps", list(STEER + "=" + i), v.sets()); } wait(4500); push(STEER, "1"); assertEquals("changed elsewhere", "Спорт", word(steer)); tap(steer); assertEquals(list(STEER + "=2"), v.sets()); wait(4500); push(STEER, "-1"); assertFalse(lit(steer)); push(STEER, "0"); assertEquals("Комфорт", word(steer));
        t.car.carObeys = true; t.car.denyWrite = true; tap(steer); assertEquals("Автомобиль не принял команду «Усилие руля»", V27Test.toast()); assertEquals("Комфорт", word(steer)); t.car.denyWrite = false; v.sets(); t.car.death.binderDied(); v.settle(); tap(steer); assertEquals("Нет связи с автомобилем", V27Test.toast()); assertTrue(v.sets().isEmpty());
    }
    @Test public void refusalAndNoLink() throws Exception {
        t.start(); show(CarButton.LIGHT_LOW, CarButton.LIGHT_AUTO, CarButton.TEMP_DRIVER); t.car.denyWrite = true; tap(CarButton.LIGHT_LOW); assertEquals("Автомобиль не принял команду «Фары: ближний»", V27Test.toast()); assertTrue(lit(CarButton.LIGHT_AUTO)); assertFalse(lit(CarButton.LIGHT_LOW));
        t.car.death.binderDied(); v.settle(); assertFalse(lit(CarButton.LIGHT_AUTO)); assertEquals("–", cell(CarButton.TEMP_DRIVER, 1).number()); tap(CarButton.LIGHT_LOW); assertEquals("Нет связи с автомобилем", V27Test.toast()); tap(CarButton.TEMP_DRIVER, 2); assertTrue(v.sets().isEmpty()); wait(3100); assertTrue("back with the link", lit(CarButton.LIGHT_AUTO)); assertEquals("21", cell(CarButton.TEMP_DRIVER, 1).number());
    }
    @Test public void settings() throws Exception {
        t.start(); MainActivity a = V210Test.open(); BarPrefs[] rows = BarPrefs.CAR_SECTIONS; int[] pages = {R.id.page_climate, R.id.page_heat, R.id.page_light, R.id.page_sound}, counts = {11, 5, 6, 6};
        for (int i = 0; i < 4; i++) { ModeBarTest.tab(a, 2 + i); View page = a.findViewById(pages[i]); assertEquals(View.VISIBLE, page.getVisibility()); GridLayout g = page.findViewById(R.id.car_buttons); List<CarButton> b = CarButton.of(rows[i]); assertEquals(counts[i], g.getChildCount()); assertEquals(counts[i], b.size());
            for (int k = 0; k < b.size(); k++) { CheckBox c = (CheckBox) g.getChildAt(k); assertFalse(c.isChecked()); assertEquals(a.getString(b.get(k).title), c.getText().toString()); c.performClick(); assertTrue(Prefs.flag(p(), b.get(k).shownKey())); } t.settle(); assertEquals(View.VISIBLE, row(rows[i]).getVisibility());
            SeekBar s = page.findViewById(R.id.car_slider_icon).findViewById(R.id.slider_bar); assertEquals(50, s.getProgress()); s.setProgress(60); assertEquals(60, Prefs.number(p(), rows[i].iconSize)); ((Switch) page.findViewById(R.id.car_switch_dark)).performClick(); assertTrue(Prefs.flag(p(), rows[i].dark)); }
        assertEquals("each its own", 50, Prefs.number(p(), "icon_size")); assertFalse(Prefs.flag(p(), "dark_icons")); GridLayout st = a.findViewById(R.id.steer_buttons); assertEquals(1, st.getChildCount()); st.getChildAt(0).performClick(); assertTrue(Prefs.flag(p(), CarButton.STEER.shownKey()));
        p().edit().putInt("gap", 7).putString("icon_pack", "09").apply(); ((Button) a.findViewById(R.id.page_climate).findViewById(R.id.car_as_modes)).performClick(); assertEquals(7, Prefs.number(p(), BarPrefs.CLIMATE.gap)); assertEquals(50, Prefs.number(p(), BarPrefs.CLIMATE.iconSize)); assertEquals("the seat's stay", 60, Prefs.number(p(), BarPrefs.HEAT.iconSize)); assertTrue("which buttons there are stays too", Prefs.flag(p(), CarButton.AUTO.shownKey()));
        String json = SettingsFile.toJson(a, p()); SettingsFile.resetAll(a, p()); assertFalse(Prefs.flag(p(), CarButton.AUTO.shownKey())); SettingsFile.fromJson(p(), json); assertTrue(Prefs.flag(p(), CarButton.AUTO.shownKey())); t.settle(); assertTrue(AppTab.diagnosticsText(a).contains("Фары: авто: " + LAMPS + " = 3"));
    }
}
