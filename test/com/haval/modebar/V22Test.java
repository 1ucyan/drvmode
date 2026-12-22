package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.os.*; import android.view.*; import android.widget.*;
import java.time.Duration; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.2 adds: mode memory, the event log, long press on the side menu, settings file and reset. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V22Test {
    ModeBarTest t = new ModeBarTest();
    static final String POWER = "car.basic.power_mode", MEM = "car.drive_setting.drive_mode_memory";
    @Before public void up() { t.up(); }
    @After public void down() { t.down(); }
    SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    void main(long ms) { ModeBarTest.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); t.settle(); }

    @Test public void appKeepsTheModeWhenTheCarHasNoMemory() throws Exception {
        p().edit().putBoolean(Prefs.MODE_MEMORY, true).apply(); t.car.cache.put(POWER, "2"); t.start(); main(9000);
        assertEquals(ModeMemory.Keeper.APP, t.s.memory().keeper());
        t.car.push(ModeBarTest.DM, "1"); t.settle(); assertEquals("1", p().getString(Prefs.LAST_MODE, null));
        t.car.push(POWER, "0"); t.settle(); t.car.push(POWER, "2"); t.settle(); t.car.push(ModeBarTest.DM, "0"); t.settle();
        assertEquals("the car's reset is not remembered", "1", p().getString(Prefs.LAST_MODE, null)); t.car.sets.clear();
        main(ModeMemory.RESTORE_MS + 100); assertEquals(Collections.singletonList(ModeBarTest.DM + "=1"), t.car.sets); assertEquals("SPORT", t.active());
        main(9000); t.car.push(ModeBarTest.DM, "2"); t.settle(); assertEquals("2", p().getString(Prefs.LAST_MODE, null));
        p().edit().putBoolean(Prefs.MODE_MEMORY, false).apply(); t.car.push(POWER, "0"); t.settle(); t.car.push(POWER, "3"); t.settle(); t.car.sets.clear(); main(ModeMemory.RESTORE_MS + 100); assertTrue("off means off", t.car.sets.isEmpty());
        String d = t.s.diagnostics(); assertTrue(d, d.contains("Связь с машиной: есть")); assertTrue(d, d.contains("Зажигание (car.basic.power_mode): 3")); assertTrue(d, d.contains("Код режима: 2"));
        List<String> log = DiagLog.lines(); assertTrue(log.toString(), log.stream().anyMatch(l -> l.contains("Память режима: было 0, ставлю SPORT")));
        assertTrue(log.size() <= DiagLog.LIMIT);
    }

    @Test public void switchFollowsAndSetsTheCarsOwnMemory() throws Exception {
        t.car.cache.put(MEM, "0"); t.start(); assertEquals(ModeMemory.Keeper.OFF, t.s.memory().keeper());
        p().edit().putBoolean(Prefs.MODE_MEMORY, true).apply(); t.settle(); assertTrue(t.car.sets.contains(MEM + "=1")); assertEquals(ModeMemory.Keeper.CAR, t.s.memory().keeper());
        t.car.push(MEM, "0"); t.settle(); assertFalse("the car's own setting is the truth", Prefs.flag(p(), Prefs.MODE_MEMORY));
        t.car.push(MEM, "1"); t.settle(); assertTrue(Prefs.flag(p(), Prefs.MODE_MEMORY));
        t.car.push(POWER, "0"); t.settle(); t.car.push(POWER, "2"); t.settle(); t.car.push(ModeBarTest.DM, "3"); t.settle(); t.car.sets.clear(); main(ModeMemory.RESTORE_MS + 100); assertTrue("the car does it itself", t.car.sets.isEmpty());
    }

    @Test public void logOutlivesARestartAndKeepsTheLast200() {
        DiagLog.init(RuntimeEnvironment.getApplication()); DiagLog.clear(); for (int i = 0; i < 250; i++) DiagLog.add("событие " + i);
        assertEquals(200, DiagLog.lines().size()); assertTrue(DiagLog.lines().get(0), DiagLog.lines().get(0).endsWith("событие 50"));
        t.start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); a.findViewById(R.id.version).performLongClick();
        android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); assertTrue(d.isShowing());
        String text = AppTab.diagnosticsText(a); assertTrue(text, text.contains("DrvMode F7 2.2")); assertTrue(text, text.contains("Служба запущена")); assertTrue(text, text.contains("policy_control:"));
        t.settle(); d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick(); assertTrue(DiagLog.lines().toString(), DiagLog.lines().isEmpty()); assertTrue(d.isShowing());
    }

    @Test public void longPressStartsTheSecondApp() throws Exception {
        ModeBarTest.apps(); t.start(); p().edit().putString(MenuButton.NAVIGATION.longAppKey(), "com.gwm.radio").apply(); t.settle(); t.smb().show(ModeBarTest.dock());
        assertEquals("a clear cover over the factory button", Collections.singleton(MenuButton.NAVIGATION), t.covers().keySet()); ImageView c = (ImageView) t.covers().get(MenuButton.NAVIGATION); assertNull(c.getDrawable());
        while (t.started() != null); assertTrue(c.performLongClick()); assertEquals("com.gwm.radio", t.started());
        c.performClick(); assertNull("a tap is passed on to SystemUI", t.started());
        p().edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").apply(); t.settle(); t.smb().show(ModeBarTest.dock()); c = (ImageView) t.covers().get(MenuButton.NAVIGATION); assertNotNull(c.getDrawable());
        c.performClick(); assertEquals("ru.maps", t.started()); c.performLongClick(); assertEquals("com.gwm.radio", t.started());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ViewGroup rows = a.findViewById(R.id.menu_buttons);
        assertEquals("Удержание: Радио", ((TextView) rows.getChildAt(3).findViewById(R.id.button_long)).getText().toString()); assertEquals("Удержание: —", ((TextView) rows.getChildAt(0).findViewById(R.id.button_long)).getText().toString());
        rows.getChildAt(0).findViewById(R.id.button_long).performClick(); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); ListView l = d.findViewById(R.id.picker_list); ModeBarTest.waitFor(() -> l.getCount() >= 3);
        ((EditText) d.findViewById(R.id.picker_search)).setText("карт"); l.performItemClick(null, 0, 0); t.settle(); assertEquals("ru.maps", Prefs.menuLongApp(p(), MenuButton.APPS)); assertNull(Prefs.menuApp(p(), MenuButton.APPS));
        a.findViewById(R.id.menu_factory).performClick(); t.settle(); for (MenuButton b : MenuButton.values()) assertNull(Prefs.menuLongApp(p(), b)); t.smb().show(ModeBarTest.dock()); assertTrue(t.covers().isEmpty());
    }

    @Test public void gestureZoneAndAppsAndFullscreen() {
        p().edit().putBoolean(Prefs.GESTURES, true).putBoolean(Prefs.NAV_BUTTONS, true).putInt(Prefs.GESTURE_ZONE, 40).apply(); t.start();
        NavControls n = t.s.navControls(); assertEquals(8 + 4 + 40, n.strip().wantedHeight());
        p().edit().putStringSet(Prefs.GESTURES_HIDDEN_IN, Collections.singleton("com.seena.app")).apply(); n.update(false, false, "com.seena.app", 1920); assertNull(n.strip()); n.update(false, false, "ru.maps", 1920); assertNotNull(n.strip());
        n.update(false, true, null, 1920); assertNotNull("off by default", n.bar()); p().edit().putBoolean(Prefs.NAV_HIDE_FULLSCREEN, true).apply(); n.update(false, true, null, 1920); assertNull(n.bar()); assertNotNull(n.strip()); n.update(false, false, null, 1920); assertNotNull(n.bar());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); assertEquals("Где не показывать полоску: 1 прилож.", ((Button) a.findViewById(R.id.gesture_apps)).getText().toString());
        assertEquals("40 px", ((TextView) a.findViewById(R.id.slider_gesture_zone).findViewById(R.id.slider_value)).getText().toString());
    }

    @Test public void settingsFileRoundTripAndResetAll() throws Exception {
        ModeBarTest.allow(); t.start();
        p().edit().putInt(Prefs.GAP, 12).putString(MenuButton.CAR.appKey(), "ru.maps").putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>(Arrays.asList("a.b", "c.d"))).putBoolean(Prefs.DARK_ICONS, true).putString(Prefs.LAST_MODE, "4").apply(); t.settle();
        assertEquals("immersive.navigation=a.b,c.d", ModeBarTest.policy());
        String json = SettingsFile.toJson(RuntimeEnvironment.getApplication(), p()); assertFalse(json.contains(Prefs.LAST_MODE)); assertTrue(json, json.contains("\"version\": \"2.2\""));
        SettingsFile.resetAll(RuntimeEnvironment.getApplication(), p()); t.settle();
        assertEquals(0, Prefs.number(p(), Prefs.GAP)); assertNull(Prefs.menuApp(p(), MenuButton.CAR)); assertTrue(Prefs.menuHiddenIn(p()).isEmpty()); assertEquals("", ModeBarTest.policy()); assertEquals("4", p().getString(Prefs.LAST_MODE, null));
        assertEquals(5, SettingsFile.fromJson(p(), json)); t.settle(); assertEquals(12, Prefs.number(p(), Prefs.GAP)); assertEquals("ru.maps", Prefs.menuApp(p(), MenuButton.CAR)); assertEquals("immersive.navigation=a.b,c.d", ModeBarTest.policy());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 2); a.findViewById(R.id.apps_show_everywhere).performClick(); t.settle();
        assertEquals("", ModeBarTest.policy()); assertTrue(Prefs.menuHiddenIn(p()).isEmpty()); assertEquals("Боковое меню возвращено во всех приложениях", ShadowToast.getTextOfLatestToast());
        t.down(); t.ctl = null; assertEquals("nothing comes back when the service stops", "", ModeBarTest.policy());
    }
}
