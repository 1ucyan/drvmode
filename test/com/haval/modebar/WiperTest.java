package com.haval.modebar;
import static org.junit.Assert.*;
import android.view.*; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** The pause between the washer and the wipers, in the settings. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class WiperTest {
    static final String KEY = "car.comfort_setting.front_wiper_work_interval";
    V217Test w = new V217Test(); ModeBarTest t = w.t; MainActivity a;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    int chosen() { RadioGroup g = a.findViewById(R.id.wiper_choice); int found = -1; for (int i = 0; i < 3; i++) if (((RadioButton) g.getChildAt(i)).isChecked()) { assertEquals("only one", -1, found); found = i; } return found; }
    String state() { return ((TextView) a.findViewById(R.id.wiper_state)).getText().toString(); }
    void tap(int i) { ((RadioGroup) a.findViewById(R.id.wiper_choice)).getChildAt(i).performClick(); w.v.settle(); }

    @Test public void setsAndShowsTheCarsWord() throws Exception {
        t.car.cache.put(KEY, "2"); t.start(); a = V210Test.open(); w.wait(1100); assertEquals(2, chosen()); assertEquals("Сейчас в машине: С задержкой", state()); assertTrue("nothing by itself", w.v.sets().isEmpty());
        for (int i : new int[] {0, 1, 2}) { tap(i); assertEquals(Arrays.asList(KEY + "=" + i), w.v.sets()); w.wait(1100); assertEquals(i, chosen()); } assertEquals("Сейчас в машине: С задержкой", state());
        w.push(KEY, "1"); w.wait(1100); assertEquals("changed on the car's screen", 1, chosen()); assertEquals("Сейчас в машине: Обычно", state());
    }
    @Test public void refusedOrUnconfirmed() throws Exception {
        t.car.cache.put(KEY, "2"); t.start(); a = V210Test.open(); w.wait(1100); t.car.denyWrite = true; tap(0); assertEquals("Автомобиль не принял команду «Дворники после омывателя: быстро»", V27Test.toast()); w.wait(1100); assertEquals(2, chosen());
        t.car.denyWrite = false; t.car.carObeys = false; tap(0); assertEquals(Arrays.asList(KEY + "=0"), w.v.sets()); assertEquals("Сейчас в машине: С задержкой", state()); w.wait(5200); assertEquals("Машина не подтвердила «Дворники после омывателя: быстро»", V27Test.toast()); assertEquals(2, chosen());
    }
    String kept() { return V217Test.p().getString("wiper_kept", null); }
    @Test public void theChoiceIsKept() throws Exception {
        String power = Vehicle.KEY_POWER; t.car.cache.put(KEY, "2"); t.car.cache.put(power, "2"); t.start(); w.wait(40000); assertNull("nothing chosen, nothing done", kept()); assertTrue(w.v.sets().isEmpty()); a = V210Test.open(); w.wait(1100); tap(0); w.push(KEY, "0"); assertEquals("0", kept()); w.wait(5000); w.v.sets();
        w.push(KEY, "2"); w.wait(500); w.push(power, "0"); w.wait(20000); assertEquals("the car going to sleep is no choice", "0", kept()); assertTrue("not with the ignition off", w.v.sets().isEmpty()); w.push(power, "2"); w.wait(4500); assertEquals("the car is starting", Collections.emptyList(), w.v.sets()); w.wait(1000); assertEquals(Arrays.asList(KEY + "=0"), w.v.sets()); w.push(KEY, "0"); w.wait(10000); w.push(KEY, "2"); w.wait(1000); assertEquals("set back late", Arrays.asList(KEY + "=0"), w.v.sets()); w.push(KEY, "0"); w.wait(30000); assertEquals("0", kept()); assertTrue(w.v.sets().isEmpty());
        w.push(KEY, "1"); w.wait(2500); assertEquals("chosen on the car's screen", "1", kept()); assertTrue(w.v.sets().isEmpty()); w.push(power, "0"); w.push(KEY, "-1"); w.wait(9000); w.push(power, "2"); w.push(KEY, "1"); w.wait(20000); assertTrue("as it should be already", w.v.sets().isEmpty()); w.push(KEY, "2"); t.car.carObeys = false; w.wait(60000); assertEquals("the car goes on refusing", 3, w.v.sets().size()); assertEquals("1", kept()); assertNull("no word about it", ShadowToast.getLatestToast());
    }
    @Test public void absentOrNoLink() throws Exception {
        t.start(); a = V210Test.open(); w.wait(1100); assertEquals(-1, chosen()); assertEquals("Машина пока не сообщила значение", state()); w.push(KEY, "-1"); tap(1); assertTrue(w.v.sets().isEmpty()); assertEquals("«Дворники после омывателя: обычно»: в этой машине такого нет", V27Test.toast()); w.wait(1100); assertEquals("not left marked", -1, chosen());
        t.car.death.binderDied(); w.v.settle(); tap(1); assertEquals("Нет связи с автомобилем", V27Test.toast()); assertTrue(w.v.sets().isEmpty()); w.wait(1100); assertEquals(-1, chosen());
    }
}
