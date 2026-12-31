package com.haval.modebar;
import static org.junit.Assert.*;
import android.app.AlertDialog; import android.content.*; import android.view.*; import android.widget.*; import java.io.*; import java.nio.file.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** 2.27: the emergency braking, the sound, DTS that is kept, whose the change of the drive mode was, the new name. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V227Test {
    static final String BRAKE = "car.intelligent_driving_setting.fas.pcs_state", A = "sys.settings.audio.", DTS = A + "sound_effect_dts_state";
    FloatTest f = new FloatTest(); V217Test w = f.w; ModeBarTest t = w.t; MainActivity a;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static SharedPreferences p() { return FloatTest.p(); }
    static List<String> one(String s) { return Collections.singletonList(s); }
    Switch brake() { return a.findViewById(R.id.brake_switch); }
    String state() { return ((TextView) a.findViewById(R.id.brake_state)).getText().toString(); }
    static AlertDialog last() { return (AlertDialog) ShadowDialog.getLatestDialog(); }

    @Test public void brakingInTheSettings() throws Exception {
        t.start(); a = V210Test.open(); w.wait(1100); assertFalse(brake().isChecked()); assertEquals("Машина пока не сообщила значение", state()); w.push(BRAKE, "1"); w.wait(1100); assertTrue(brake().isChecked()); assertEquals("Сейчас в машине: включено", state()); w.v.sets();
        brake().performClick(); AlertDialog d = last(); assertTrue(d.isShowing()); assertTrue("not yet", brake().isChecked()); assertTrue(w.v.sets().isEmpty()); d.getButton(-2).performClick(); w.wait(1100); assertTrue("no is no", w.v.sets().isEmpty()); assertTrue(brake().isChecked());
        t.car.carObeys = false; brake().performClick(); last().getButton(-1).performClick(); w.v.settle(); assertEquals(one(BRAKE + "=0"), w.v.sets()); w.wait(1100); assertTrue("the car has not said so", brake().isChecked()); w.push(BRAKE, "0"); w.wait(1100); assertFalse(brake().isChecked()); assertTrue(state().startsWith("Сейчас в машине: отключено"));
        t.car.carObeys = true; AlertDialog before = last(); brake().performClick(); w.v.settle(); assertSame("no question to switch it on", before, last()); assertEquals(one(BRAKE + "=1"), w.v.sets()); w.push(BRAKE, "1"); w.wait(1100); assertTrue(brake().isChecked());
        brake().setChecked(false); assertTrue("dragged, as good as a tap", last().isShowing()); assertNotSame(before, last()); assertTrue(brake().isChecked()); last().getButton(-2).performClick(); w.wait(1100); assertTrue(w.v.sets().isEmpty());
        brake().performClick(); w.push(BRAKE, "0"); last().getButton(-1).performClick(); w.v.settle(); assertTrue("already off: not on again", w.v.sets().isEmpty());
        w.push(Vehicle.KEY_POWER, "0"); w.push(Vehicle.KEY_POWER, "2"); w.wait(60000); assertTrue("nothing by itself", w.v.sets().isEmpty());
        t.car.death.binderDied(); w.v.settle(); before = last(); brake().performClick(); w.v.settle(); assertSame(before, last()); assertEquals("Нет связи с автомобилем", V27Test.toast()); assertTrue(w.v.sets().isEmpty());
    }
    @Test public void brakingOnAStone() throws Exception {
        t.car.cache.put(BRAKE, "1"); t.start(); f.on(); p().edit().putString(Prefs.FLOAT_STONES, "BRAKE").apply(); t.settle(); FloatTest.open(t); w.v.sets(); MenuItem i = f.stone(0); assertTrue(i.on); assertNull(i.about); assertEquals("Торможение", i.name); assertNotNull(i.hold);
        f.tap(i, 0); assertTrue("a touch does not switch it off", w.v.sets().isEmpty()); assertEquals("Чтобы отключить экстренное торможение, коснитесь и подержите", V27Test.toast());
        f.stone(0).hold.run(); w.v.settle(); assertEquals(one(BRAKE + "=0"), w.v.sets()); w.push(BRAKE, "0"); i = f.stone(0); assertFalse(i.on); assertEquals("red", MenuItem.About.DANGER, i.about);
        f.tap(i, 0); assertTrue("nor on, until the user wants it", w.v.sets().isEmpty()); assertEquals("Чтобы включить экстренное торможение, коснитесь и подержите", V27Test.toast()); f.stone(0).hold.run(); w.v.settle(); assertEquals(one(BRAKE + "=1"), w.v.sets()); w.push(BRAKE, "1"); w.push(BRAKE, "0");
        p().edit().putBoolean("brake_tap", true).apply(); t.settle(); f.tap(f.stone(0), 0); assertEquals(one(BRAKE + "=1"), w.v.sets()); w.push(BRAKE, "1"); assertTrue(f.stone(0).on); assertNull(f.stone(0).about);
    }
    @Test public void soundOnTheBar() throws Exception {
        t.car.cache.put(A + "media_volume", "18"); t.car.cache.put(DTS, "0"); t.start(); w.show(CarButton.VOLUME_MEDIA, CarButton.DTS); assertEquals(View.VISIBLE, w.row(BarPrefs.SOUND).getVisibility()); assertEquals("18", w.cell(CarButton.VOLUME_MEDIA, 1).number()); w.v.sets();
        w.tap(CarButton.VOLUME_MEDIA, 2); assertEquals(one(A + "media_volume=19"), w.v.sets()); w.push(A + "media_volume", "19"); w.tap(CarButton.VOLUME_MEDIA, 0); assertEquals(one(A + "media_volume=18"), w.v.sets());
        assertFalse(w.lit(CarButton.DTS)); w.tap(CarButton.DTS); assertEquals(one(DTS + "=3"), w.v.sets()); w.push(DTS, "3"); assertTrue(w.lit(CarButton.DTS)); w.tap(CarButton.DTS); assertEquals("not 1", one(DTS + "=0"), w.v.sets()); w.push(DTS, "0"); assertFalse(w.lit(CarButton.DTS));
    }
    @Test public void dtsOnTheSoundPage() throws Exception {
        t.car.cache.put(DTS, "0"); for (String k : new String[] {"media", "navi", "voice", "phone", "ring"}) t.car.cache.put(A + k + "_volume", "10"); t.start(); f.on(); FloatTest.open(t); f.go(FloatMenu.Page.VOLUME); w.v.sets(); MenuItem i = f.item(MenuItem.Role.BELOW); assertFalse(i.on); f.tap(i, 0); assertEquals(one(DTS + "=3"), w.v.sets()); w.push(DTS, "3"); assertTrue(f.item(MenuItem.Role.BELOW).on);
        w.push(DTS, "-1"); for (MenuItem m : f.items()) assertNotEquals("no such thing in this car", MenuItem.Role.BELOW, m.role);
    }
    String kept() { return p().getString(Prefs.DTS_KEPT, null); }
    @Test public void dtsIsKept() throws Exception {
        String power = Vehicle.KEY_POWER; t.car.cache.put(DTS, "0"); t.car.cache.put(power, "2"); t.start(); w.show(CarButton.DTS); w.wait(40000); assertNull("nothing chosen, nothing done", kept()); assertTrue(w.v.sets().isEmpty()); w.tap(CarButton.DTS); w.push(DTS, "3"); assertEquals("3", kept()); w.wait(5000); w.v.sets();
        w.push(power, "0"); w.push(DTS, "0"); w.wait(20000); assertEquals("3", kept()); assertTrue(w.v.sets().isEmpty()); w.push(power, "2"); w.wait(6000); assertEquals("back after the start", one(DTS + "=3"), w.v.sets()); w.push(DTS, "3"); w.wait(40000); assertTrue(w.v.sets().isEmpty());
        w.push(DTS, "0"); w.wait(2500); assertEquals("chosen on the car's screen", "0", kept()); w.push(power, "0"); w.wait(9000); w.push(power, "2"); w.wait(20000); assertTrue("as it should be", w.v.sets().isEmpty());
    }
    @Test public void whoseTheModeWas() throws Exception {
        t.start(); w.push(ModeBarTest.DM, "4"); assertTrue(String.join("\n", DiagLog.lines()), String.join("\n", DiagLog.lines()).contains("Режим от машины: 4, OneTap его не включал")); t.s.setMode(DriveMode.SPORT, result -> { }); w.push(ModeBarTest.DM, DriveMode.SPORT.code); assertTrue(String.join("\n", DiagLog.lines()), String.join("\n", DiagLog.lines()).contains("Режим от машины: " + DriveMode.SPORT.code + ", по команде OneTap")); w.push(ModeBarTest.DM, "4"); w.push(ModeBarTest.DM, DriveMode.SPORT.code); assertTrue(String.join("\n", DiagLog.lines()).contains("Режим от машины: " + DriveMode.SPORT.code + ", OneTap его не включал"));
    }
    @Test public void settingsOfTheOldName() throws Exception {
        File old = new File(SettingsFile.folder(), SettingsFile.OLD_NAME), now = SettingsFile.file(); SettingsFile.folder().mkdirs(); now.delete(); try { Files.write(old.toPath(), "{}".getBytes()); assertEquals(old, SettingsFile.saved()); Files.write(now.toPath(), "{}".getBytes()); assertEquals(now, SettingsFile.saved()); } finally { old.delete(); now.delete(); } assertEquals(now, SettingsFile.saved());
    }
    @Test public void name() throws Exception {
        Context c = RuntimeEnvironment.getApplication(); assertEquals("OneTap", c.getString(R.string.app_name)); for (java.lang.reflect.Field s : R.string.class.getFields()) assertFalse(s.getName(), c.getString(s.getInt(null)).contains("DrvMode")); assertNotNull(c.getDrawable(R.mipmap.ic_onetap)); assertNotNull(c.getDrawable(R.drawable.logo));
    }
}
