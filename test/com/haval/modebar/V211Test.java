package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.os.Looper; import android.provider.Settings; import android.view.*; import android.widget.*;
import java.time.Duration; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.11 adds: place 4 of the seat, the app's own comfort entry, the cruise control on the status bar. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V211Test {
    static final String REST = "car.comfort.setting.chair_rest_set_swt", ANSWER = REST + "_fb", FACTORY = "car.comfort_setting.seat_welcome_config", ACC = "car.intelligent_driving_info.acc_state", POWER = "car.basic.power_mode";
    static final String CAR_LAST = "custom_car.comfort.setting.chair_mem_posn_set_swt_memory", LEFT = REST + "=2";
    /** Where the seat goes when the ignition goes off: on() sets place 3 aside for that. */
    static final String GONE = back(3);
    V27Test v = new V27Test(); ModeBarTest t = v.t;
    @Before public void up() { v.up(); t.car.cache.put(POWER, "2"); t.car.cache.put(FACTORY, "1"); t.car.cache.put(ANSWER, "0"); t.car.cache.put(ACC, "1"); p().edit().putBoolean(Prefs.CRUISE_SHOW, true).apply(); }
    @After public void down() { v.down(); }
    static Context app() { return RuntimeEnvironment.getApplication(); }
    static SharedPreferences p() { return Prefs.of(app()); }
    static String back(int n) { return V27Test.SEAT + "=" + (n + 3); }
    static List<String> list(String... s) { return Arrays.asList(s); }
    void push(String key, String value) throws Exception { t.car.push(key, value); v.settle(); }
    /** In small steps: what the main thread asks for gets to the car's thread at its own time. */
    void wait(int ms) { int step = ms > 5000 ? 500 : 100; for (int i = 0; i < ms; i += step) v.main(step); }
    static final String MODE = "car.basic.app_mode_fb";
    /** What was sent since the last call, without the word on the rest mode (restModeAroundPlaceFour has that). */
    List<String> sets() { List<String> r = v.sets(); r.removeIf(x -> x.startsWith(MODE)); return r; }
    void tapFour() { four().performClick(); v.settle(); wait(2600); }
    void holdFour() { four().performLongClick(); v.settle(); wait(600); }
    void on() { p().edit().putInt(Prefs.SEAT_AWAY, 3).putBoolean(Prefs.SEAT_COMFORT, true).apply(); v.settle(); }
    /** Ignition off, and what was sent within the next two seconds. */
    List<String> leave() throws Exception { push(POWER, "0"); wait(2000); return sets(); }
    List<String> start() throws Exception { push(POWER, "3"); wait(1500); assertEquals("nothing while the engine is started", list(), sets()); push(POWER, "2"); wait(2000); return sets(); }
    ImageView four() { return (ImageView) V27Test.seats(t).getChildAt(3); }
    ComfortSeat comfort() { return (ComfortSeat) ModeBarTest.get(t.s, "comfort"); }

    // ----- place 4 -----

    @Test public void tapMovesAndLongPressSaves() throws Exception {
        t.start(); p().edit().putBoolean("seat_visible", true).apply(); t.settle(); assertEquals(View.VISIBLE, four().getVisibility()); for (int i = 0; i < 3; i++) assertFalse("places 1-3 are never saved", V27Test.seats(t).getChildAt(i).isLongClickable());
        tapFour(); assertEquals(list(LEFT), sets()); assertEquals("so that nobody taps again", "Положение 4: кресло поедет через секунду", V27Test.toast()); ShadowToast.reset(); wait(5000); assertNull("a move has no answer", ShadowToast.getLatestToast());
        holdFour(); assertEquals(list(REST + "=1"), sets()); assertNull("not before the seat says so", ShadowToast.getLatestToast()); push(ANSWER, "1"); assertEquals("Положение 4 сохранено", V27Test.toast()); push(ANSWER, "0"); ShadowToast.reset(); wait(5000); assertNull(ShadowToast.getLatestToast());
        push(ANSWER, "1"); assertNull("saved by I Space, not by us", ShadowToast.getLatestToast()); push(ANSWER, "0");
        holdFour(); push(ANSWER, "-1"); assertEquals("Кресло не сохранило положение 4", V27Test.toast()); push(ANSWER, "0"); holdFour(); wait(3100); assertEquals("Кресло не подтвердило сохранение положения 4", V27Test.toast()); sets();
        t.car.cache.put(V27Test.GEAR, "4"); tapFour(); assertEquals("Кресло двигается только в P на стоящей машине", V27Test.toast()); holdFour(); assertEquals("Положение 4 сохраняется только в P на стоящей машине", V27Test.toast());
        p().edit().putBoolean(Prefs.SEAT_ONLY_PARKED, false).apply(); holdFour(); assertTrue("saving is for P under any rule", sets().isEmpty()); tapFour(); assertEquals(list(LEFT), sets());
        t.car.cache.put(V27Test.GEAR, "3"); t.car.denyWrite = true; holdFour(); assertEquals("Кресло не сохранило положение 4", V27Test.toast()); ShadowToast.reset(); wait(5000); assertNull("said once", ShadowToast.getLatestToast());
    }
    @Test public void restModeAroundPlaceFour() throws Exception {
        String on = MODE + "=1", off = MODE + "=2"; t.start(); p().edit().putBoolean("seat_visible", true).apply(); t.settle();
        four().performLongClick(); v.settle(); assertEquals("the mode first", list(on), v.sets()); wait(400); assertTrue(v.sets().isEmpty()); wait(200); assertEquals(list(REST + "=1"), v.sets()); wait(2000); assertTrue(v.sets().isEmpty()); wait(1500); assertEquals(list(off), v.sets()); wait(60000); assertTrue("once", v.sets().isEmpty());
        four().performClick(); v.settle(); assertEquals(list(on), v.sets()); wait(900); assertTrue("the seat does not listen at once", v.sets().isEmpty()); wait(200); assertEquals("a second later", list(LEFT), v.sets()); wait(120000); assertTrue("closing the mode would take the seat back", v.sets().isEmpty()); four().performClick(); v.settle(); assertEquals("open already", list(LEFT), v.sets());
        four().performLongClick(); v.settle(); wait(600); assertEquals("saved while there", list(REST + "=1"), v.sets()); wait(60000); assertTrue("and stays", v.sets().isEmpty()); V27Test.seats(t).getChildAt(0).performClick(); v.settle(); wait(600); assertEquals("closed before another place", list(off, back(1)), v.sets()); V27Test.seats(t).getChildAt(0).performClick(); v.settle(); assertEquals("and no delay without it", list(back(1)), v.sets()); wait(60000); assertTrue(v.sets().isEmpty());
        four().performClick(); v.settle(); wait(400); four().performClick(); v.settle(); four().performClick(); v.settle(); assertEquals(list(on), v.sets()); wait(700); assertEquals("impatient taps are one", list(LEFT), v.sets()); push(V27Test.GEAR, "2"); wait(60000); assertTrue("setting off does not move the seat", v.sets().isEmpty());
        four().performClick(); v.settle(); assertEquals("Кресло двигается только в P на стоящей машине", V27Test.toast()); wait(60000); assertTrue("nor does a refusal", v.sets().isEmpty()); push(V27Test.GEAR, "3"); push(POWER, "0"); wait(60000); push(POWER, "2"); wait(60000); assertTrue("the driver may have moved the seat with its own buttons: it is left alone", v.sets().isEmpty());
        four().performLongClick(); v.settle(); wait(600); assertEquals("nor is it moved before a save", list(on, REST + "=1"), v.sets()); wait(60000); assertTrue(v.sets().isEmpty()); four().performClick(); v.settle(); assertEquals("opened anew", list(off), v.sets()); wait(600); assertEquals(list(on), v.sets()); wait(800); assertTrue(v.sets().isEmpty()); wait(200); assertEquals(list(LEFT), v.sets()); four().performClick(); v.settle(); assertEquals("once", list(LEFT), v.sets());
        push(POWER, "0"); push(POWER, "2"); four().performClick(); v.settle(); wait(200); V27Test.seats(t).getChildAt(0).performClick(); v.settle(); wait(5000); assertEquals("another place while it is opened anew", list(off, off, back(1)), v.sets()); wait(60000); assertTrue(v.sets().isEmpty());
        four().performClick(); v.settle(); wait(500); V27Test.seats(t).getChildAt(0).performClick(); v.settle(); wait(5000); assertEquals("another place chosen meanwhile", list(on, off, back(1)), v.sets()); wait(60000); assertTrue(v.sets().isEmpty());
        four().performClick(); v.settle(); wait(500); t.car.cache.put(V27Test.GEAR, "4"); four().performClick(); v.settle(); assertEquals("Кресло двигается только в P на стоящей машине", V27Test.toast()); wait(5000); assertEquals("closed: the seat has not moved", list(on, off), v.sets()); t.car.cache.put(V27Test.GEAR, "3");
        t.car.cache.put(V27Test.GEAR, "4"); tapFour(); holdFour(); assertTrue("not in P: the car hears nothing", v.sets().isEmpty()); t.car.cache.put(V27Test.GEAR, "3");
        four().performClick(); v.settle(); t.car.cache.put(V27Test.GEAR, "4"); wait(1100); assertEquals("out of P while waiting", list(on), v.sets()); wait(3500); assertEquals(list(off), v.sets()); t.car.cache.put(V27Test.GEAR, "3");
        four().performLongClick(); v.settle(); wait(600); v.sets(); t.down(); assertEquals("not left open after a save", list(off), v.sets());
    }
    @Test public void aRestartDoesNotMoveTheSeat() throws Exception {
        t.start(); p().edit().putBoolean("seat_visible", true).apply(); t.settle(); tapFour(); v.sets(); t.down(); assertTrue("an update of the app", v.sets().isEmpty()); t.start(); wait(60000); assertTrue(v.sets().isEmpty());
        V27Test.seats(t).getChildAt(1).performClick(); v.settle(); wait(600); assertEquals("still known", list(MODE + "=2", back(2)), v.sets()); tapFour(); v.sets(); t.down(); Settings.Global.putInt(app().getContentResolver(), Settings.Global.BOOT_COUNT, 77); t.start(); V27Test.seats(t).getChildAt(1).performClick(); v.settle(); wait(600); assertEquals("the head unit has started anew", list(back(2)), v.sets());
    }
    @Test public void placeFourNeedsTheIgnition() throws Exception {
        t.start(); p().edit().putBoolean("seat_visible", true).apply(); t.settle();
        for (String power : new String[] {"0", "1", "3"}) { push(POWER, power); tapFour(); assertEquals("Положение 4 работает только при включённом зажигании", V27Test.toast()); ShadowToast.reset(); holdFour(); assertEquals("Положение 4 работает только при включённом зажигании", V27Test.toast()); assertTrue("the doors stay as they are", v.sets().isEmpty()); }
        V27Test.seats(t).getChildAt(1).performClick(); v.settle(); assertEquals("the others do without", list(back(2)), v.sets()); t.car.cache.remove(POWER); tapFour(); assertEquals("unknown: the car decides", list(MODE + "=1", LEFT), v.sets());
        push(POWER, "2"); on(); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); wait(40000); v.sets(); push(POWER, "0"); wait(40000); push(POWER, "2"); wait(40000); assertEquals("closed at once; the comfort entry never opens it", list(MODE + "=2", GONE, back(1)), v.sets());
    }
    @Test public void savedFromTheSettingsToo() throws Exception {
        MainActivity a = V210Test.open(); ModeBarTest.tab(a, 1); a.findViewById(R.id.seat_four_save).performClick(); assertEquals("Служба кнопок не запущена", V27Test.toast()); assertTrue(t.car.sets.isEmpty());
        t.start(); a.findViewById(R.id.seat_four_save).performClick(); v.settle(); wait(600); assertEquals(list(REST + "=1"), sets()); GridLayout g = a.findViewById(R.id.seat_slots); assertEquals(4, g.getChildCount()); assertEquals("Положение 4", ((CheckBox) g.getChildAt(3)).getText().toString());
        ((CheckBox) g.getChildAt(3)).performClick(); t.settle(); assertFalse(Prefs.flag(p(), "seat_show_4")); assertEquals(View.GONE, four().getVisibility());
        for (SeatPack pack : SeatPack.values()) { assertEquals(4, pack.icons().length); assertEquals("ic_seat_" + pack.number + "_4", app().getResources().getResourceEntryName(pack.icon(SeatSlot.FOUR))); assertNotNull(app().getDrawable(pack.icon(SeatSlot.FOUR))); }
    }

    // ----- comfort entry -----

    @Test public void offAtFirstMovesNothing() throws Exception { t.start(); assertFalse(Prefs.flag(p(), Prefs.SEAT_COMFORT)); assertTrue(leave().isEmpty()); assertTrue(start().isEmpty()); }
    @Test public void leavesAndComesBack() throws Exception {
        t.start(); p().edit().putBoolean("seat_visible", true).apply(); on(); assertEquals("the car's own one gives way", list(FACTORY + "=0"), sets()); V27Test.seats(t).getChildAt(1).performClick(); v.settle(); assertEquals(list(back(2)), sets());
        push(POWER, "0"); wait(900); assertTrue("not at once", sets().isEmpty()); wait(200); assertEquals(list(GONE), sets()); push(V27Test.GEAR, "-1"); wait(20000); assertTrue("once", sets().isEmpty()); assertTrue(comfort().isAway());
        push(V27Test.GEAR, "3"); assertEquals("to the place chosen last", list(back(2)), start()); assertFalse(comfort().isAway()); push(POWER, "3"); push(POWER, "2"); wait(3000); assertTrue("once", sets().isEmpty());
        assertEquals(list(GONE), leave()); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); assertEquals(list(back(1)), start()); assertEquals(list(GONE), leave()); p().edit().putInt(Prefs.SEAT_BACK, Prefs.SEAT_BACK_NONE).apply(); assertTrue(start().isEmpty()); assertFalse(comfort().isAway());
        p().edit().putBoolean(Prefs.SEAT_COMFORT, false).apply(); v.settle(); assertEquals("and gets its work back", list(FACTORY + "=1"), sets()); assertTrue(leave().isEmpty());
    }
    @Test public void onlyInParkAndStanding() throws Exception {
        t.start(); on(); sets(); p().edit().putBoolean(Prefs.SEAT_ONLY_PARKED, false).apply(); v.settle();
        for (String[] no : new String[][] {{"4", "0.0"}, {"1", "0.0"}, {"-1", "0.0"}, {"3", "0.5"}, {"3", "60"}, {"3", "-1"}}) { t.car.cache.put(V27Test.GEAR, no[0]); t.car.cache.put(V27Test.SPEED, no[1]); assertTrue(no[0] + " " + no[1], leave().isEmpty()); assertFalse(comfort().isAway()); assertTrue(start().isEmpty()); }
        t.car.cache.put(V27Test.GEAR, "3"); t.car.cache.put(V27Test.SPEED, "0.0"); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); assertEquals(list(GONE), leave()); push(POWER, "2"); t.car.cache.put(V27Test.GEAR, "4"); ShadowToast.reset(); wait(2000); assertTrue("already on the way", sets().isEmpty()); assertEquals("Кресло не вернулось: нажмите кнопку своего положения в P", V27Test.toast());
        t.car.cache.put(V27Test.GEAR, "3"); wait(60000); push(POWER, "3"); push(POWER, "2"); wait(2000); assertTrue("no second try", sets().isEmpty());
    }
    @Test public void quickTurnsOfTheIgnition() throws Exception {
        t.start(); on(); sets(); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); push(POWER, "0"); wait(500); push(POWER, "2"); wait(5000); assertTrue("off for half a second", sets().isEmpty());
        assertEquals(list(GONE), leave()); push(POWER, "2"); wait(500); push(POWER, "0"); wait(2000); assertEquals("still away, sent there again", list(GONE), sets()); assertEquals(list(back(1)), start());
        push(POWER, "1"); wait(5000); assertTrue("accessories: the driver stays", sets().isEmpty()); push(POWER, "0"); wait(2000); assertEquals(list(GONE), sets()); push(POWER, "1"); wait(2000); assertTrue(sets().isEmpty()); push(POWER, "2"); wait(2000); assertEquals(list(back(1)), sets());
    }
    @Test public void comesBackAfterTheHeadUnitWasOff() throws Exception {
        t.start(); on(); sets(); p().edit().putInt(Prefs.SEAT_BACK, 2).apply(); assertEquals(list(GONE), leave()); t.down(); t.car.cache.put(POWER, "0"); t.start(); wait(5000); assertTrue("starting with the ignition off moves nothing", sets().isEmpty()); t.down();
        t.car.cache.put(POWER, "2"); t.start(); wait(2000); assertEquals(list(back(2)), sets()); t.down(); t.start(); wait(5000); assertTrue("not at every start", sets().isEmpty());
        assertFalse("not in the settings file", SettingsFile.toJson(app(), p()).contains("\"away\""));
    }
    @Test public void driversPlace() throws Exception {
        t.start(); p().edit().putBoolean("seat_visible", true).apply(); on(); sets(); assertNull("nothing chosen yet", comfort().backSlot()); assertEquals(list(GONE), leave()); assertTrue(start().isEmpty());
        assertEquals(R.string.comfort_no_back, comfort().stateText()); Settings.Global.putString(app().getContentResolver(), CAR_LAST, "6"); t.settle(); assertNull("the place for getting out is nobody's own", comfort().backSlot());
        V27Test.seats(t).getChildAt(0).performClick(); v.settle(); assertEquals(SeatSlot.ONE, comfort().backSlot()); assertEquals(R.string.comfort_on, comfort().stateText()); tapFour(); assertEquals("nor is place 4", SeatSlot.ONE, comfort().backSlot()); V27Test.seats(t).getChildAt(2).performClick(); v.settle(); wait(600); assertEquals("tapped to get out", SeatSlot.ONE, comfort().backSlot());
        Settings.Global.putString(app().getContentResolver(), CAR_LAST, "5"); t.settle(); assertEquals("chosen on the car's screen", SeatSlot.TWO, comfort().backSlot()); sets();
        assertEquals(list(GONE), leave()); V27Test.seats(t).getChildAt(0).performClick(); v.settle(); assertEquals(list(back(1)), sets()); assertFalse("the driver has brought it back", comfort().isAway()); assertTrue(start().isEmpty());
        p().edit().putInt(Prefs.SEAT_AWAY, 1).apply(); assertEquals("the last place has become the one for getting out", SeatSlot.TWO, comfort().backSlot()); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); assertNull("one place for both", comfort().backSlot()); assertEquals(R.string.comfort_no_back, comfort().stateText()); assertEquals(list(back(1)), leave()); assertTrue(start().isEmpty());
        p().edit().putInt(Prefs.SEAT_BACK, 9).putInt(Prefs.SEAT_AWAY, 9).apply(); assertNull(comfort().awaySlot()); comfort().backSlot();
    }
    @Test public void handsOverWithTheCar() throws Exception {
        t.start(); MainActivity a = V210Test.open(); ModeBarTest.tab(a, 1); Switch s = a.findViewById(R.id.seat_comfort); assertFalse(s.isChecked()); s.performClick(); v.settle(); assertTrue("the car's own one stays while there is nowhere to go", sets().isEmpty()); assertEquals(R.string.comfort_choose, comfort().stateText()); assertTrue(leave().isEmpty()); push(POWER, "2");
        RadioGroup to = a.findViewById(R.id.comfort_away); assertEquals(3, to.getChildCount()); assertEquals(-1, to.getCheckedRadioButtonId()); to.getChildAt(2).performClick(); v.settle(); assertEquals(3, Prefs.number(p(), Prefs.SEAT_AWAY)); assertEquals(list(FACTORY + "=0"), sets()); p().edit().putInt(Prefs.SEAT_BACK, 1).apply(); assertEquals(R.string.comfort_on, comfort().stateText()); p().edit().remove(Prefs.SEAT_BACK).apply();
        push(FACTORY, "1"); assertEquals("switched on in the car's menu", R.string.comfort_factory_on, comfort().stateText()); assertTrue("does not fight", sets().isEmpty()); assertTrue("two would mix", leave().isEmpty()); push(POWER, "2"); wait(1500); assertEquals(app().getString(R.string.comfort_factory_on), ModeBarTest.text(a.findViewById(R.id.page_seats), R.id.comfort_state));
        s.performClick(); v.settle(); assertTrue(sets().isEmpty()); s.performClick(); v.settle(); assertEquals(list(FACTORY + "=0"), sets()); SettingsFile.resetAll(app(), p()); v.settle(); assertEquals("a reset gives it back", list(FACTORY + "=1"), sets());
        push(FACTORY, "0"); on(); assertTrue("was off", sets().isEmpty()); p().edit().putBoolean(Prefs.SEAT_COMFORT, false).apply(); v.settle(); assertTrue("stays off", sets().isEmpty());
        push(FACTORY, "1"); t.car.denyWrite = true; on(); assertEquals("Машина не дала выключить заводскую комфортную посадку", V27Test.toast()); ShadowToast.reset(); p().edit().putInt("gap", 3).apply(); v.settle(); assertNull("not asked at every change", ShadowToast.getLatestToast());
        RadioGroup g = a.findViewById(R.id.comfort_back); assertEquals(5, g.getChildCount()); assertTrue(((RadioButton) g.getChildAt(0)).isChecked()); g.getChildAt(2).performClick(); assertEquals(2, Prefs.number(p(), Prefs.SEAT_BACK)); assertFalse(((RadioButton) g.getChildAt(0)).isChecked()); assertTrue(((RadioButton) ((RadioGroup) V210Test.open().findViewById(R.id.comfort_back)).getChildAt(2)).isChecked());
    }
    @Test public void noLinkAtTheSwitch() throws Exception { t.car.cache.remove(FACTORY); t.start(); on(); assertTrue(sets().isEmpty()); push(FACTORY, "1"); assertEquals("as soon as the car tells", list(FACTORY + "=0"), sets()); }

    // ----- cruise -----

    static Object bar(ModeBarTest t) { return ModeBarTest.get(t.s, "cruiseBar"); }
    static LinearLayout cruiseRow(ModeBarTest t) { return (LinearLayout) ModeBarTest.get(bar(t), "row"); }
    static WindowManager.LayoutParams cruiseAt(ModeBarTest t) { return (WindowManager.LayoutParams) ModeBarTest.get(bar(t), "params"); }
    static void cruise(ModeBarTest t, String state) throws Exception { t.car.cache.put(V27Test.SPEED, "42.3"); t.car.push(ACC, "2"); t.settle(); t.car.push(ACC, state); t.settle(); }
    String shown() { LinearLayout r = cruiseRow(t); if (r.getVisibility() != View.VISIBLE) return "-"; ImageView i = (ImageView) r.getChildAt(0); return String.format("%08X", i.getImageTintList().getDefaultColor()).substring(2) + (i.getImageAlpha() < 255 ? " dim" : "") + " " + ((TextView) r.getChildAt(1)).getText(); }
    void speed(String s) { t.car.cache.put(V27Test.SPEED, s); }
    void press(int key) throws Exception { push(V27Test.KEY, "[" + key + ",0]"); push(V27Test.KEY, "[" + key + ",1]"); }

    @Test public void cruiseStates() throws Exception {
        t.start(); assertEquals("not possible", "-", shown()); push(ACC, "2"); assertEquals("FFFFFF dim ", shown()); speed("42.3"); push(ACC, "3"); assertEquals("00F5D2 45", shown()); push(ACC, "5"); assertEquals("FFB547 45", shown()); push(ACC, "3"); assertEquals("the same speed again", "00F5D2 45", shown());
        push(ACC, "1"); assertEquals("the brake: no number at once", "FFFFFF dim ", shown()); wait(1500); push(ACC, "2"); wait(5000); assertEquals("no blinking", "FFFFFF dim ", shown()); push(ACC, "1"); wait(2100); assertEquals("-", shown()); push(ACC, "2"); push(ACC, "-1"); assertEquals("-", shown());
        push(ACC, "2"); push(ACC, "9"); assertEquals("unknown to us", "-", shown()); push(ACC, "2"); t.car.death.binderDied(); v.settle(); assertEquals("-", shown());
    }
    @Test public void setSpeedAsOnTheDrive() throws Exception {
        t.start(); push(ACC, "2"); speed("12.0"); push(ACC, "3"); assertEquals("not below 30", "00F5D2 30", shown()); press(4001); assertEquals("00F5D2 30", shown()); press(4000); assertEquals("00F5D2 35", shown()); press(4000); assertEquals("00F5D2 40", shown());
        push(ACC, "2"); press(4000); speed("40.0"); push(ACC, "3"); assertEquals("43 from the dashboard", "00F5D2 43", shown()); press(4001); assertEquals("00F5D2 40", shown()); press(4001); assertEquals("00F5D2 35", shown()); press(4002); press(4003); assertEquals("00F5D2 35", shown());
        push(ACC, "2"); speed("40.0"); push(ACC, "5"); assertEquals("switched on with the gas pressed", "FFB547 43", shown()); press(4000); assertEquals("FFB547 45", shown()); push(ACC, "2"); t.car.cache.remove(V27Test.SPEED); push(ACC, "3"); assertEquals("no speed, no number", "00F5D2 ", shown()); press(4000); assertEquals("00F5D2 ", shown());
    }
    @Test public void unknownSpeedAfterARestart() throws Exception { t.car.cache.put(ACC, "3"); speed("60"); t.start(); assertEquals("00F5D2 ", shown()); press(4000); assertEquals("00F5D2 ", shown()); push(ACC, "2"); push(ACC, "3"); assertEquals("00F5D2 64", shown()); }
    @Test public void placeAndHiding() throws Exception {
        t.start(); cruise(t, "3"); int one = t.lp().width / 6; WindowManager.LayoutParams c = cruiseAt(t); assertEquals("half a button after the modes", ModeBarTest.x(t.lp()) + 6 * one + one / 2, ModeBarTest.x(c)); assertEquals(t.lp().height, c.height); assertTrue("touches go through", (c.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0);
        V29Test.release(); p().edit().putInt("gap", 0).apply(); t.settle(); assertEquals("the sign of an update is at the other end", ModeBarTest.x(t.lp()) + 6 * one + one / 2, ModeBarTest.x(c)); p().edit().putInt("indent", 5000).apply(); t.settle(); assertEquals("no room on the right", ModeBarTest.x(t.lp()) - one / 2 - one - c.width, ModeBarTest.x(c)); p().edit().remove("indent").apply();
        push(ModeBarTest.CAM, "1"); assertEquals("-", shown()); push(ModeBarTest.CAM, "0"); assertEquals("00F5D2 45", shown()); t.inset(60); t.inset(0); t.settle(); assertEquals("full screen", "-", shown()); t.inset(60); t.settle(); assertEquals("00F5D2 45", shown());
        p().edit().putBoolean("dark_icons", true).apply(); t.settle(); assertEquals("00766A 45", shown()); p().edit().putBoolean("dark_icons", false).putBoolean("visible", false).apply(); t.settle(); one = t.lp().width / 6; assertEquals("alone, after the sign", 128 + 128 + one + one / 2, ModeBarTest.x(c) + (ServiceSwitch.isAllowed(app()) ? 0 : 128)); assertEquals("00F5D2 45", shown());
        MainActivity a = V210Test.open(); Switch s = a.findViewById(R.id.switch_cruise); assertTrue(s.isChecked()); s.performClick(); t.settle(); assertEquals("-", shown()); push(ACC, "2"); push(ACC, "3"); assertEquals("-", shown()); s.performClick(); t.settle(); assertEquals("00F5D2 45", shown());
        String d = AppTab.diagnosticsText(a); assertTrue(d, d.contains("Круиз (acc_state): 3, показываю HOLDS 45")); assertTrue(d, d.contains("Своя комфортная посадка: выключена"));
    }
}
