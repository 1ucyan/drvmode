package com.haval.modebar;
import static org.junit.Assert.*;
import android.graphics.drawable.Drawable; import android.view.*; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;

/** 2.30: names on the stones, minus and plus nearer to the number, signs that tell the light from the climate, braking off by a tap. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V230Test {
    FloatTest f = new FloatTest(); V217Test w = f.w; ModeBarTest t = w.t;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static android.content.SharedPreferences p() { return FloatTest.p(); }

    @Test public void offByATapIsASetting() throws Exception {
        p().edit().putBoolean("brake_tap", true).apply(); t.start(); MainActivity a = V210Test.open(); Switch s = a.findViewById(R.id.brake_tap); assertEquals("Отключать одиночным нажатием", s.getText().toString()); assertFalse("a tick of an older version was for on, not for off", s.isChecked()); w.show(CarButton.BRAKE); View b = w.cell(CarButton.BRAKE, 0); w.push(V227Test.BRAKE, "1"); w.v.sets();
        b.performClick(); w.v.settle(); assertTrue(w.v.sets().isEmpty()); assertEquals("Чтобы отключить экстренное торможение, коснитесь и подержите", V27Test.toast()); s.performClick(); b.performClick(); w.v.settle(); assertEquals(V227Test.one(V227Test.BRAKE + "=0"), w.v.sets()); w.push(V227Test.BRAKE, "0"); b.performClick(); w.v.settle(); assertEquals("and on again", V227Test.one(V227Test.BRAKE + "=1"), w.v.sets());
        w.push(V227Test.BRAKE, "1"); b.performLongClick(); w.v.settle(); assertEquals("a hold still does", V227Test.one(V227Test.BRAKE + "=0"), w.v.sets()); w.push(V227Test.BRAKE, "-1"); b.performClick(); w.v.settle(); assertTrue(w.v.sets().isEmpty()); assertTrue(V27Test.toast(), V27Test.toast().contains("Экстренное торможение"));
        w.push(V227Test.BRAKE, "1"); s.performClick(); b.performClick(); w.v.settle(); assertTrue("as before", w.v.sets().isEmpty());
    }
    @Test public void sectionsHaveNames() throws Exception {
        t.start(); p().edit().putString(Prefs.FLOAT_STONES, "page_climate,page_seats,page_modes,page_apps,page_volume,page_radio,STEER,AUTO").apply(); f.on(); FloatTest.open(t); String[] names = {"Климат", "Кресла", "Режимы", "Приложения", "Звук", "Радио"}; for (int i = 0; i < 6; i++) assertEquals(names[i], f.stone(i).name); assertEquals("2", f.stone(0).value); assertEquals("Обычный", f.stone(2).value); assertNull(f.stone(6).name); assertEquals("whose AUTO it is", "Климат", f.stone(7).name); t.s.floatMenu().close();
        MainActivity a = V210Test.open(); ModeBarTest.tab(a, 8); MenuEditor e = (MenuEditor) ((ViewGroup) a.findViewById(R.id.float_editor)).getChildAt(0); assertEquals("Кресла", e.items().get(1).name); assertEquals("Спорт", e.items().get(2).value); assertEquals("Климат", e.items().get(7).name); Switch s = a.findViewById(R.id.float_names); assertEquals("Отображать названия функций на камнях", s.getText().toString()); assertTrue("on at first", s.isChecked()); s.performClick(); t.settle();
        assertNull("the picture in the settings follows", e.items().get(1).name); assertEquals("Спорт", e.items().get(2).name); assertNull(e.items().get(2).value); FloatTest.open(t); assertNull(f.stone(0).name); assertEquals("2", f.stone(0).value); assertEquals("Обычный", f.stone(2).name); assertNull(f.stone(3).name); assertNull(f.stone(7).name); assertNull(e.items().get(7).name); f.w.push(ModeBarTest.DM, "1"); assertEquals("Спорт", f.stone(2).name);
    }
    @Test public void seatsSayWhoseTheyAre() throws Exception {
        t.start(); p().edit().putBoolean(Prefs.FLOAT_NAMES, false).putString(Prefs.FLOAT_STONES, "HEAT_DRIVER,VENT_DRIVER,HEAT_PASSENGER,VENT_PASSENGER,HEAT_WHEEL").putString(Prefs.FLOAT_WIDGET, "HEAT_DRIVER").apply(); f.on(); FloatTest.open(t); String[] whose = {"водитель", "водитель", "пассажир", "пассажир", null}; for (int i = 0; i < 5; i++) assertEquals("whatever the setting", whose[i], f.stone(i).name);
        assertEquals("0", f.stone(0).value); assertFalse(f.stone(0).on); w.push(V217Test.SEAT_HEAT, "3"); assertEquals("3", f.stone(0).value); assertTrue(f.stone(0).on); assertEquals("3", FloatTest.handle(t).widget().value); w.v.sets(); f.tap(f.stone(0), 0); assertEquals(V227Test.one(V217Test.SEAT_HEAT + "=0"), w.v.sets()); t.car.death.binderDied(); w.v.settle(); FloatTest.menu(t).draw(new android.graphics.Canvas()); assertFalse(f.stone(1).ready);
    }
    static int middle(View v) { return (v.getLeft() + v.getRight()) / 2; }
    @Test public void minusAndPlusStandNearer() throws Exception {
        t.start(); for (int gap : new int[] {0, 12}) { p().edit().putInt(BarPrefs.CLIMATE.gap, gap).apply(); w.show(CarButton.AUTO, CarButton.TEMP_DRIVER, CarButton.AC); ButtonRow row = w.row(BarPrefs.CLIMATE); WindowManager.LayoutParams at = w.at(BarPrefs.CLIMATE); ModeBarTest.lay(row, at.width, at.height); View less = w.cell(CarButton.TEMP_DRIVER, 0), number = w.cell(CarButton.TEMP_DRIVER, 1), more = w.cell(CarButton.TEMP_DRIVER, 2), auto = w.cell(CarButton.AUTO, 0), ac = w.cell(CarButton.AC, 0); int one = auto.getWidth();
            assertEquals("nearer", (one + gap) * 5 / 6f, middle(number) - middle(less), 1); assertEquals((one + gap) * 5 / 6f, middle(more) - middle(number), 1); assertEquals("for a finger as wide as before", one, less.getWidth()); assertEquals(one, more.getWidth()); assertEquals("its neighbours as far as they were", one + gap, middle(less) - middle(auto)); assertEquals(one + gap, middle(ac) - middle(more)); assertEquals("the window ends with the row", at.width, ac.getRight()); assertTrue("they do not meet", less.getRight() <= more.getLeft());
            w.v.sets(); for (int[] x : new int[][] {{less.getLeft() + 2, -1}, {less.getRight() - 2, -1}, {more.getLeft() + 2, 1}, {more.getRight() - 2, 1}}) { for (int action : new int[] {0, 1}) { MotionEvent m = MotionEvent.obtain(0, 0, action, x[0], at.height / 2f, 0); row.dispatchTouchEvent(m); m.recycle(); } w.v.settle(); assertEquals("at " + x[0], V227Test.one(V217Test.H + "driver_temperature_stepless=" + (21 + x[1] * 0.5f)), w.v.sets()); w.push(V217Test.H + "driver_temperature", "21.0"); w.wait(5000); w.v.sets(); } }
    }
    @Test public void whoseWordItIs() throws Exception {
        Set<Integer> all = new HashSet<>(); for (CarButton b : new CarButton[] {CarButton.AUTO, CarButton.LIGHT_AUTO, CarButton.LIGHT_OFF, CarButton.CLIMATE_POWER}) { Drawable d = RuntimeEnvironment.getApplication().getDrawable(b.icon()); assertEquals("as large as the others", d.getIntrinsicWidth(), d.getIntrinsicHeight()); all.add(b.icon()); } assertEquals(4, all.size());
    }
}
