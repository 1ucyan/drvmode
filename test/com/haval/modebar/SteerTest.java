package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.view.*; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** The steering effort: the button says what the car is at, and "Сохранять выбранный вручную режим усилия руля". */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class SteerTest {
    static final String STEER = V217Test.STEER, DM = ModeBarTest.DM, POWER = Vehicle.KEY_POWER;
    V217Test w = new V217Test(); ModeBarTest t = w.t; CarButton b = CarButton.STEER;
    @Before public void up() { w.up(); t.car.cache.put(POWER, "2"); }
    @After public void down() { w.down(); }
    static SharedPreferences p() { return V217Test.p(); }
    String word() { String l = w.cell(b, 0).letter(); return l == null ? null : l.equals("Л") ? "Лёгкий" : l.equals("К") ? "Комфорт" : l.equals("С") ? "Спорт" : l; }
    void keep(boolean on) { p().edit().putBoolean("steer_keep", on).apply(); w.v.settle(); }
    /** What was written to the steering effort since the last call. */
    List<String> sets() { List<String> r = new ArrayList<>(); for (String s : w.v.sets()) if (s.startsWith(STEER)) r.add(s.substring(STEER.length() + 1)); return r; }
    /** As the car does it in the log of 25.12.2026: the effort first, the mode after it. */
    void mode(String code, String effort, int between) throws Exception { if (effort != null) w.push(STEER, effort); w.wait(between); w.push(DM, code); }
    void go() { t.start(); w.show(b); w.wait(9000); sets(); ShadowToast.reset(); }

    @Test public void saysWhatTheCarIsAt() throws Exception {
        go(); assertEquals("Комфорт", word()); assertEquals("Усилие руля: Комфорт", String.valueOf(w.cell(b, 0).getContentDescription())); assertEquals("no dots", -1, w.cell(b, 0).level());
        w.push(STEER, "1"); assertEquals("the car's own screen", "Спорт", word()); w.push(STEER, "2"); assertEquals("Лёгкий", word()); w.tap(b); assertEquals("at once", "Комфорт", word()); w.push(STEER, "0"); w.wait(1000); mode("1", "1", 100); assertEquals("a new drive mode right after a tap", "Спорт", word()); w.wait(5000); assertEquals("Спорт", word());
        w.push(STEER, "-1"); assertNull(word()); assertEquals("Усилие руля", String.valueOf(w.cell(b, 0).getContentDescription())); w.push(STEER, "3"); assertNull(word()); w.push(STEER, "0"); assertEquals("Комфорт", word());
        t.car.carObeys = false; w.tap(b); w.wait(4500); assertEquals("the car says nothing new", "Спорт", word()); mode("2", null, 0); assertEquals("after a new mode its word counts", "Комфорт", word());
        android.graphics.Bitmap m = android.graphics.Bitmap.createBitmap(78, 60, android.graphics.Bitmap.Config.ARGB_8888); View v = w.cell(b, 0); v.layout(0, 0, 78, 60); v.draw(new android.graphics.Canvas(m));
        assertEquals("nothing by itself", Collections.emptyList(), sets().subList(1, 1));
    }
    @Test public void offLeavesTheCarAlone() throws Exception { go(); w.tap(b); assertEquals(Arrays.asList("1"), sets()); mode("2", "2", 100); w.wait(20000); assertTrue(sets().isEmpty()); assertEquals("Лёгкий", word()); w.push(POWER, "0"); w.push(STEER, "-1"); w.push(POWER, "2"); w.push(STEER, "0"); w.wait(20000); assertTrue(sets().isEmpty()); }
    @Test public void keptOverTheDriveModes() throws Exception {
        go(); keep(true); assertEquals("what is on", "0", p().getString("steer_kept", null)); assertTrue(sets().isEmpty()); w.tap(b); w.push(STEER, "1"); assertEquals(Arrays.asList("1"), sets()); assertEquals("1", p().getString("steer_kept", null)); w.wait(5000); ShadowToast.reset();
        for (int late : new int[] {100, 900}) for (String[] m : new String[][] {{"2", "2"}, {"0", "0"}}) { mode(m[0], m[1], late); w.wait(500); assertTrue("the car first", sets().isEmpty()); w.wait(400); assertEquals("mode " + m[0], Arrays.asList("1"), sets()); w.push(STEER, "1"); assertEquals("Спорт", word()); w.wait(12000); assertTrue("once", sets().isEmpty()); assertEquals("not taken for a choice", "1", p().getString("steer_kept", null)); }
        w.push(DM, "2"); w.wait(300); w.push(STEER, "2"); w.wait(800); assertEquals("the effort after the mode", Arrays.asList("1"), sets()); w.push(STEER, "1"); w.wait(1000); w.push(STEER, "2"); w.wait(800); assertEquals("and once more, late", Arrays.asList("1"), sets()); w.push(STEER, "1"); w.wait(12000); assertTrue(sets().isEmpty()); assertNull("no word about it", ShadowToast.getLatestToast()); assertEquals("1", p().getString("steer_kept", null));
        t.car.carObeys = false; mode("0", "0", 100); w.wait(30000); assertEquals("the car goes on telling another", Arrays.asList("1", "1", "1"), sets()); t.car.denyWrite = true; mode("2", "2", 100); w.wait(30000); assertNull(ShadowToast.getLatestToast()); t.car.denyWrite = false; sets();
        keep(false); mode("0", "0", 100); w.wait(9000); assertTrue(sets().isEmpty());
    }
    @Test public void choiceOnTheCarsScreen() throws Exception {
        go(); keep(true); w.push(STEER, "2"); w.wait(1000); assertEquals("wait for a new mode", "0", p().getString("steer_kept", null)); w.wait(1500); assertEquals("2", p().getString("steer_kept", null)); assertTrue(sets().isEmpty()); mode("1", "1", 100); w.wait(1000); assertEquals(Arrays.asList("2"), sets()); w.push(STEER, "2"); w.wait(5000);
        w.push(STEER, "1"); w.wait(500); w.push(STEER, "0"); w.wait(2500); assertEquals("the last one", "0", p().getString("steer_kept", null)); w.tap(b); w.tap(b); w.push(STEER, "1"); w.push(STEER, "2"); w.wait(9000); assertEquals("quick taps, late answers", "2", p().getString("steer_kept", null)); assertEquals(Arrays.asList("1", "2"), sets());
    }
    @Test public void keptOverAStart() throws Exception {
        go(); w.tap(b); w.push(STEER, "1"); w.wait(5000); keep(true); sets(); w.push(POWER, "0"); w.push(STEER, "-1"); w.push(DM, "404"); w.wait(20000); assertTrue("not with the ignition off", sets().isEmpty()); assertEquals("1", p().getString("steer_kept", null));
        w.push(POWER, "2"); w.push(STEER, "3"); w.wait(100); w.push(STEER, "0"); w.wait(2300); w.push(DM, "0"); w.wait(2000); assertTrue("the car is starting", sets().isEmpty()); w.wait(1500); assertEquals(Arrays.asList("1"), sets()); w.push(STEER, "1"); w.wait(20000); assertTrue(sets().isEmpty()); assertEquals("1", p().getString("steer_kept", null));
        w.down(); w.up(); p().edit().putBoolean("steer_keep", true).putString("steer_kept", "1").apply(); t.start(); w.show(b); w.wait(4500); assertTrue(sets().isEmpty()); w.wait(1000); assertEquals("the head unit has started", Arrays.asList("1"), sets()); w.wait(5000); assertEquals("1", p().getString("steer_kept", null));
        t.car.death.binderDied(); w.v.settle(); t.car.cache.put(STEER, "2"); w.wait(3500); w.wait(6000); assertEquals("the link is back", Arrays.asList("1"), sets()); assertEquals("1", p().getString("steer_kept", null));
    }
    @Test public void settings() throws Exception {
        go(); MainActivity a = V210Test.open(); Switch s = a.findViewById(R.id.steer_keep); TextView state = a.findViewById(R.id.steer_keep_state); assertEquals("Сохранять выбранный вручную режим усилия руля", s.getText().toString()); assertFalse(s.isChecked()); s.performClick(); w.v.settle(); w.wait(3000); assertTrue(Prefs.flag(p(), "steer_keep")); assertEquals("Сохраняется: Комфорт", state.getText().toString());
        w.tap(b); w.push(STEER, "1"); w.wait(5000); assertEquals("Сохраняется: Спорт", state.getText().toString()); assertTrue(AppTab.diagnosticsText(a).contains("Сохранять усилие руля: включено, 1")); String json = SettingsFile.toJson(a, p()); SettingsFile.resetAll(a, p()); assertFalse(Prefs.flag(p(), "steer_keep")); SettingsFile.fromJson(p(), json); assertEquals("1", ChoiceKeeper.What.STEER.kept(p())); s.performClick(); w.wait(3000);
    }
}
