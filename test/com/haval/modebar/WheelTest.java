package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.os.*; import android.view.*; import android.widget.*;
import java.time.Duration; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.4 adds: actions on a long and a double press of the steering wheel's Mute button. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class WheelTest {
    static final String KEY = "sys.other.keyevent_notify", CAM = "sys.avm.preview_control_action";
    ModeBarTest t = new ModeBarTest();
    @Before public void up() { t.up(); }
    @After public void down() { t.down(); }
    SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    void set(WheelAction a) { p().edit().putString(Prefs.WHEEL_HOLD, a.name()).apply(); }
    void main(long ms) { ModeBarTest.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); t.settle(); }
    void key(int action) throws Exception { t.car.push(KEY, "[1006," + action + "]"); t.settle(); }
    void hold() throws Exception { key(0); main(1050); key(3); }
    void click() throws Exception { key(0); main(100); key(1); main(100); }
    Intent service() { return ModeBarTest.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService(); }

    @Test public void onlyALongPressActs() throws Exception {
        t.car.cache.put(KEY, "[1006,0]"); set(WheelAction.NEXT_MODE);
        t.start(); main(3000); assertTrue("an old press read at the start is not a press", t.car.sets.isEmpty()); assertEquals(0, t.s.lastWheelPress(WheelButton.MUTE)); t.car.cache.put(KEY, "[1006,1]");
        click(); click(); click(); main(2000); assertTrue("short presses are the car's", t.car.sets.isEmpty()); assertTrue(t.s.lastWheelPress(WheelButton.MUTE) > 0);
        key(0); main(900); assertTrue(t.car.sets.isEmpty()); main(150); assertEquals(Arrays.asList(ModeBarTest.DM + "=1"), t.car.sets); main(3000); key(2); key(3); assertEquals("once a press", 1, t.car.sets.size());
        key(0); main(500); key(2); assertEquals(1, t.car.sets.size()); main(600); assertEquals("the car's own long press does not stop ours", 2, t.car.sets.size()); key(3);
        key(0); main(500); key(4); main(2000); assertEquals("cancelled", 2, t.car.sets.size());
        for (String v : new String[] {"[1007,0]", "", "x", "[1006]", "[1006,z]", "null"}) t.car.push(KEY, v); t.settle(); main(2000); assertEquals(2, t.car.sets.size());
        key(0); t.car.death.binderDied(); t.settle(); main(2000); assertEquals("link lost in the middle", 2, t.car.sets.size());
    }
    @Test public void doublePress() throws Exception {
        p().edit().putString(Prefs.WHEEL_DOUBLE, "CAMERA").apply(); set(WheelAction.NEXT_MODE); t.start(); String cam = CAM + "=1";
        click(); main(500); click(); main(1000); assertTrue("two slow presses are not a pair", t.car.sets.isEmpty());
        click(); click(); main(1000); assertEquals(Arrays.asList(cam), t.car.sets);
        click(); click(); click(); main(1000); assertEquals("three are a pair and one", 2, t.car.sets.size());
        click(); hold(); assertEquals("a long second press is a long press", Arrays.asList(cam, cam, ModeBarTest.DM + "=1"), t.car.sets);
        hold(); click(); main(1000); assertEquals("a long press is not the first of a pair", 4, t.car.sets.size());
    }
    @Test public void nothingIsAssignedAtFirst() throws Exception { t.start(); hold(); click(); click(); main(2000); assertTrue(t.car.sets.isEmpty()); assertNull(service()); }
    @Test public void modesGoRound() throws Exception {
        set(WheelAction.NEXT_MODE); t.start(); String dm = ModeBarTest.DM + "=";
        hold(); assertEquals("Режим: Спорт", ShadowToast.getTextOfLatestToast()); assertEquals("SPORT", t.active()); hold(); hold(); assertEquals(Arrays.asList(dm + 1, dm + 2, dm + 0), t.car.sets);
        t.car.push(ModeBarTest.DM, "4"); t.settle(); hold(); assertEquals("from a mode outside the round", dm + 0, t.car.sets.get(3));
        for (DriveMode m : DriveMode.values()) p().edit().putBoolean(m.wheelKey(), m == DriveMode.SAND).apply(); hold(); assertEquals(dm + 4, t.car.sets.get(4)); hold(); assertEquals("already there", 5, t.car.sets.size());
        p().edit().putBoolean(DriveMode.SAND.wheelKey(), false).apply(); hold(); assertEquals(5, t.car.sets.size()); assertEquals("Для кнопок руля не отмечен ни один режим", ShadowToast.getTextOfLatestToast());
    }
    @Test public void climateAndOtherActions() throws Exception {
        ModeBarTest.apps(); set(WheelAction.CLIMATE); t.start(); hold();
        Intent i = service(); assertEquals("com.gwm.intent.action.TOGGLE_HVAC_CONTROLS", i.getAction()); assertEquals("com.gwm.app.hvac", i.getPackage());
        set(WheelAction.CAMERA); t.car.push(ModeBarTest.CAM, "1"); t.settle(); hold(); assertEquals("open already, so close", Arrays.asList(CAM + "=0"), t.car.sets);
        t.car.denyWrite = true; hold(); assertEquals("Автомобиль не принял команду «Камера 360»", ShadowToast.getTextOfLatestToast());
        p().edit().putString(Prefs.WHEEL_HOLD, "APP").putString(Prefs.WHEEL_HOLD_APP, "com.seena.app").apply(); hold(); assertEquals("com.seena.app", ModeBarTest.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getComponent().getPackageName());
        set(WheelAction.PLAY_PAUSE); hold(); for (WheelAction a : new WheelAction[] {WheelAction.HOME, WheelAction.BACK, WheelAction.SIDE_MENU}) { set(a); hold(); }
        p().edit().putString(Prefs.WHEEL_HOLD, "FROM_THE_FUTURE").apply(); hold();
    }
    @Test public void settingsPage() throws Exception {
        ModeBarTest.apps(); t.start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 10); assertEquals(View.VISIBLE, a.findViewById(R.id.page_wheel).getVisibility()); View card = a.findViewById(R.id.wheel_modes_card), row = a.findViewById(R.id.wheel_hold); TextView act = row.findViewById(R.id.wheel_row_action); assertEquals(View.GONE, card.getVisibility()); assertEquals("Ничего", act.getText().toString());
        pick(row, WheelAction.NEXT_MODE); assertEquals("Следующий режим вождения", act.getText().toString()); assertEquals(View.VISIBLE, card.getVisibility()); assertEquals(WheelAction.NEXT_MODE, Prefs.wheelAction(p(), Prefs.WHEEL_HOLD));
        GridLayout g = a.findViewById(R.id.wheel_modes); for (int i = 0; i < 6; i++) assertEquals(i < 3, ((CheckBox) g.getChildAt(i)).isChecked()); g.getChildAt(3).performClick(); assertTrue(Prefs.flag(p(), DriveMode.SNOW.wheelKey())); assertTrue("the button on the bar stays", Prefs.flag(p(), DriveMode.SNOW.shownKey()));
        pick(row, WheelAction.APP); assertEquals("not before an app is chosen", WheelAction.NEXT_MODE, Prefs.wheelAction(p(), Prefs.WHEEL_HOLD));
        android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); ListView l = d.findViewById(R.id.picker_list); ModeBarTest.waitFor(() -> l.getCount() >= 3); int n = 0; while (!((Apps.App) l.getItemAtPosition(n)).packageName.equals("com.seena.app")) n++; l.performItemClick(null, n, n);
        assertEquals("Открыть «Seena»", act.getText().toString()); assertEquals("com.seena.app", p().getString(Prefs.WHEEL_HOLD_APP, null));
        String json = SettingsFile.toJson(a, p()); p().edit().clear().apply(); SettingsFile.fromJson(p(), json); assertEquals(WheelAction.APP, Prefs.wheelAction(p(), Prefs.WHEEL_HOLD));
        View two = a.findViewById(R.id.wheel_double); pick(row, WheelAction.CLIMATE); assertEquals(View.GONE, card.getVisibility()); pick(two, WheelAction.NEXT_MODE); assertEquals(View.VISIBLE, card.getVisibility()); assertEquals("each has its own", WheelAction.CLIMATE, Prefs.wheelAction(p(), Prefs.WHEEL_HOLD));
        TextView last = a.findViewById(R.id.wheel_last); assertTrue(last.getText().toString().startsWith("Нажмите любую")); click(); main(1100); assertTrue(last.getText().toString(), last.getText().toString().startsWith("Последнее нажатие: Mute, "));
    }
    static void pick(View row, WheelAction a) { row.performClick(); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); d.getListView().performItemClick(null, a.ordinal(), a.ordinal()); ModeBarTest.shadowOf(Looper.getMainLooper()).idle(); }
}
