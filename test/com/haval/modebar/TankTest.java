package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.view.*; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** The Tank 700: how it is told from the F7, its modes, its camera and the sizes of its screen. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w2880dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class TankTest {
    static final String PROJECT = "persist.vendor.gwm.cfg.project.code"; static final String[] CODES = {"0", "1", "2", "8", "3", "4", "5"}, NAMES = {"Обычный", "Спорт", "Эко", "Авто", "Снег", "Песок", "Грязь"};
    ModeBarTest t = new ModeBarTest();
    @Before public void up() throws Exception { forget(); ShadowSystemProperties.override(PROJECT, "134"); t.up(); }
    @After public void down() throws Exception { t.down(); forget(); }
    static void forget() throws Exception { java.lang.reflect.Field f = CarModel.class.getDeclaredField("found"); f.setAccessible(true); f.set(null, null); }
    static SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    static MainActivity open() { return Robolectric.buildActivity(MainActivity.class).setup().visible().get(); }
    /** Of our window on this wide screen. */
    static int x(WindowManager.LayoutParams p) { return 2880 - p.x - p.width; }
    /** The codes of the modes whose buttons are bright. */
    String lit() { StringBuilder b = new StringBuilder(); for (int i = 0; i < t.bar().getChildCount(); i++) if (t.bar().getChildAt(i).isSelected()) b.append(CODES[i]); return b.toString(); }

    @Test public void toldApart() throws Exception {
        assertEquals(CarModel.TANK_700, CarModel.current()); assertEquals(CarModel.TANK_700, CarModel.of("", "TANK")); assertEquals("another project of the same make", CarModel.F7, CarModel.of("135", "TANK"));
        assertEquals(CarModel.F7, CarModel.of("", "HAVAL")); assertEquals(CarModel.F7, CarModel.of("101", "F7")); assertEquals(CarModel.F7, CarModel.of("", null));
        forget(); ShadowSystemProperties.override(PROJECT, "101"); assertEquals(CarModel.F7, CarModel.current()); assertTrue(CarModel.signs(), CarModel.signs().startsWith("проект 101, модель "));
    }
    @Test public void everyModeSendsItsCode() throws Exception {
        t.start(); assertEquals(7, t.bar().getChildCount()); assertEquals("0", lit());
        for (int i = 0; i < 7; i++) { assertEquals(NAMES[i], String.valueOf(t.bar().getChildAt(i).getContentDescription())); t.car.push(ModeBarTest.DM, "404"); t.settle(); assertEquals("", lit()); int n = t.car.sets.size(); t.tap(i); t.settle(); assertEquals(CODES[i], lit()); assertEquals(ModeBarTest.DM + "=" + CODES[i], t.car.sets.get(n)); }
        for (String none : new String[] {"6", "16", "404", "-1"}) { t.car.push(ModeBarTest.DM, none); t.settle(); assertEquals("no button for " + none, "", lit()); }
        Set<Integer> all = new HashSet<>(); for (IconPack pack : IconPack.values()) { assertEquals(7, pack.icons().length); for (int i = 0; i < 7; i++) { int icon = pack.icons()[i]; assertEquals(pack.icon(CarModel.TANK_700.modes.get(i)), icon); assertNotNull(t.s.getDrawable(icon)); all.add(icon); } } assertEquals(35, all.size());
    }
    @Test public void cameraByButtonAndByReverse() throws Exception {
        t.start(); for (String open : new String[] {"1", "3"}) { t.car.push(ModeBarTest.CAM, open); t.settle(); assertEquals("camera " + open, View.GONE, t.bar().getVisibility()); t.car.push(ModeBarTest.CAM, "0"); t.settle(); assertEquals(View.VISIBLE, t.bar().getVisibility()); }
    }
    @Test public void sizes() throws Exception {
        ModeBarTest.allow(); t.start(); t.inset(100); int one = t.lp().width / 7; assertEquals(87, one); assertEquals(100, t.lp().height); assertEquals(144, t.mlp().width); assertEquals(144, x(t.mlp())); assertEquals(288 + one, x(t.lp()));
        p().edit().putBoolean("seat_visible", true).apply(); t.settle(); assertEquals(288 + one, x(V27Test.seatParams(t))); assertEquals(288 + 6 * one, x(t.lp())); assertTrue("left half", x(t.lp()) + t.lp().width < 1440);
    }
    @Test public void settingsAreLarger() throws Exception {
        MainActivity a = open(); assertEquals(1.3f, a.getResources().getDisplayMetrics().density, 0.001f); assertEquals(1040 * 1.3f, a.getResources().getDimension(R.dimen.sections_width), 1); assertEquals("the buttons on the bar keep the system's size", ModeBarService.autoHeight(RuntimeEnvironment.getApplication()), ModeBarService.autoHeight(a));
        assertEquals(1, RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density, 0); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); ModeBarTest.lay(root, 2736, 980); ViewGroup tabs = a.findViewById(R.id.tabs); assertEquals("the last tab can be reached", tabs.getHeight() - tabs.getPaddingBottom(), tabs.getChildAt(tabs.getChildCount() - 1).getBottom() + ((LinearLayout.LayoutParams) tabs.getChildAt(tabs.getChildCount() - 1).getLayoutParams()).bottomMargin); ScrollView list = (ScrollView) tabs.getParent(); assertTrue(list.canScrollVertically(1)); list.scrollTo(0, 5000); assertFalse(list.canScrollVertically(1)); assertTrue("no smaller than on the F7", tabs.getChildAt(1).getHeight() >= 66);
        a.finish(); CarModel.forced = CarModel.F7; try { assertEquals(1, open().getResources().getDisplayMetrics().density, 0); } finally { CarModel.forced = null; }
    }
    @Test public void settingsAndWheel() throws Exception {
        t.start(); MainActivity a = open(); GridLayout g = a.findViewById(R.id.modes), w = a.findViewById(R.id.wheel_modes); assertEquals(7, g.getChildCount()); assertEquals(7, w.getChildCount());
        for (int i = 0; i < 7; i++) { assertEquals(NAMES[i], ((CheckBox) g.getChildAt(i)).getText().toString()); assertTrue(((CheckBox) g.getChildAt(i)).isChecked()); assertEquals("slippery ones only when asked for", i < 4, ((CheckBox) w.getChildAt(i)).isChecked()); }
        g.getChildAt(6).performClick(); t.settle(); assertEquals(View.GONE, t.bar().getChildAt(6).getVisibility()); assertFalse(Prefs.flag(p(), "show_5"));
        t.car.push(ModeBarTest.DM, "2"); t.settle(); ModeButtons modes = (ModeButtons) ModeBarTest.get(t.s, "modes"); modes.next(); t.settle(); assertEquals("8", lit()); modes.next(); t.settle(); assertEquals("0", lit());
        t.car.push(ModeBarTest.DM, "5"); t.settle(); String text = AppTab.diagnosticsText(a); assertTrue(text, text.contains("Машина: Tank 700 (проект 134, модель ")); assertEquals("Грязь", a.getString(DriveMode.fromCode("5").title));
    }
}
