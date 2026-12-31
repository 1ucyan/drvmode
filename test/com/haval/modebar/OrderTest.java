package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.view.*; import android.widget.*;
import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;

/** 2.21: the sections of the status bar are dragged, and the buttons stand in the same order. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class OrderTest {
    V217Test w = new V217Test(); ModeBarTest t = w.t;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static SharedPreferences p() { return V217Test.p(); }
    MainActivity a; ViewGroup tabs;
    /** The bar as high as in the car: a button is 52 wide. */
    void start() throws Exception { t.start(); t.inset(60); t.settle(); }
    void open() { a = V210Test.open(); tabs = a.findViewById(R.id.tabs); lay(); }
    void lay() { ModeBarTest.lay(((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0), 1792, 1020); }
    View tab(int name) { for (int k = 0; k < tabs.getChildCount(); k++) if (a.getString(name).contentEquals(String.valueOf(tabs.getChildAt(k).getContentDescription()))) return tabs.getChildAt(k); throw new AssertionError(); }
    /** The finger on the screen: the view moves under it, as in life. */
    void touch(View v, int action, float x, float y) { int[] at = new int[2]; v.getLocationOnScreen(at); MotionEvent e = MotionEvent.obtain(0, 0, action, at[0] + x, y, 0); e.offsetLocation(-at[0], -at[1]); v.dispatchTouchEvent(e); e.recycle(); lay(); }
    int middle(View v) { int[] at = new int[2]; v.getLocationOnScreen(at); return at[1] + v.getHeight() / 2; }
    List<String> names() { List<String> n = new ArrayList<>(); for (int k = 0; k < tabs.getChildCount(); k++) if (tabs.getChildAt(k).getContentDescription() != null) n.add(tabs.getChildAt(k).getContentDescription().toString()); return n.subList(0, 6); }

    @Test public void dragged() throws Exception {
        p().edit().putBoolean("seat_visible", true).apply(); start(); w.show(CarButton.FRONT_HEAT, CarButton.LIGHT_LOW); open(); assertEquals("as they stand on the bar", Arrays.asList("Режимы кресла", "Режимы вождения", "Климат", "Подогрев и обдув", "Свет", "Звук"), names()); assertTrue(ModeBarTest.x(V27Test.seatParams(t)) < ModeBarTest.x(t.lp()));
        View light = tab(R.string.tab_light); int y = middle(light), step = light.getHeight() + 2; float grip = light.getWidth() - 12; touch(light, 0, grip, y); touch(light, 2, grip, y - 20); for (int i = 1; i <= 4; i++) touch(light, 2, grip, y - i * step); touch(light, 1, grip, y - 4 * step); t.settle();
        assertEquals(Arrays.asList("Свет", "Режимы кресла", "Режимы вождения", "Климат", "Подогрев и обдув", "Звук"), names()); assertEquals("LIGHT,SEATS,MODES,CLIMATE,HEAT,SOUND", p().getString(Prefs.BAR_ORDER, null)); assertEquals(128 + 52, ModeBarTest.x(w.at(BarPrefs.LIGHT))); assertTrue(ModeBarTest.x(w.at(BarPrefs.LIGHT)) < ModeBarTest.x(V27Test.seatParams(t))); assertTrue(ModeBarTest.x(t.lp()) < ModeBarTest.x(w.at(BarPrefs.CLIMATE)));
        assertEquals("a drag opens nothing", View.VISIBLE, a.findViewById(R.id.page_modes).getVisibility()); light.performClick(); assertEquals("its own page wherever it stands", View.VISIBLE, a.findViewById(R.id.page_light).getVisibility());
        // By the whole row after a long press, and back down past the last one: no further.
        y = middle(light); touch(light, 0, 60, y); light.performLongClick(); for (int i = 1; i <= 7; i++) touch(light, 2, 60, y + i * step); touch(light, 1, 60, y + 7 * step); t.settle(); assertEquals("SEATS,MODES,CLIMATE,HEAT,SOUND,LIGHT", p().getString(Prefs.BAR_ORDER, null)); View dock = tab(R.string.tab_dock); y = middle(dock); touch(dock, 0, dock.getWidth() - 12, y); touch(dock, 2, 100, y - 200); touch(dock, 1, 100, y - 200); assertEquals("the others do not move", "SEATS,MODES,CLIMATE,HEAT,SOUND,LIGHT", p().getString(Prefs.BAR_ORDER, null));
    }
    @Test public void startsBehindTheButtonOfTheMenu() throws Exception { ModeBarTest.allow(); p().edit().putBoolean(Prefs.MENU_BUTTON, false).putString(Prefs.BAR_ORDER, "HEAT,x,HEAT").apply(); start(); w.show(CarButton.HEAT_WHEEL); assertEquals(128 + 52, ModeBarTest.x(w.at(BarPrefs.HEAT))); assertEquals(128 + 52 * 2 + 35, ModeBarTest.x(t.lp())); p().edit().putBoolean(Prefs.MENU_BUTTON, true).apply(); t.settle(); assertEquals(256 + 52, ModeBarTest.x(w.at(BarPrefs.HEAT))); }
    @Test public void placesOfAnOlderVersion() throws Exception {
        int modes = 52 * 6; p().edit().putInt("position", 1000).putInt("light_position", 0).putInt("heat_position", 300).apply(); start(); assertFalse("moved as soon as the height is known", p().contains("position")); w.show(CarButton.LIGHT_LOW, CarButton.FRONT_HEAT);
        t.s.onDestroy(); for (String k : new String[] {"position", "light_position", "heat_position", Prefs.BAR_ORDER, "indent", "light_indent"}) p().edit().remove(k).apply(); p().edit().putInt("position", 500).putInt("light_position", 200).apply(); start(); assertFalse(p().contains("position")); assertFalse(p().contains("light_position")); assertEquals("where they were", (1920 - modes) / 2, ModeBarTest.x(t.lp()), 1); assertEquals((1920 - 52) / 5, ModeBarTest.x(w.at(BarPrefs.LIGHT)), 1); assertEquals("the one without a place", 180, ModeBarTest.x(w.at(BarPrefs.CLIMATE))); assertEquals("CLIMATE", BarPrefs.order(p()).stream().filter(b -> b == BarPrefs.CLIMATE || b == BarPrefs.LIGHT || b == BarPrefs.MODES).findFirst().get().name());
    }
    @Test public void cruiseIsOffAtFirst() { assertFalse(Prefs.flag(p(), Prefs.CRUISE_SHOW)); open(); assertFalse(((Switch) a.findViewById(R.id.switch_cruise)).isChecked()); assertEquals("При длительном нажатии сработает и основная функция кнопки: она отключит включённый ранее круиз.", ((TextView) a.findViewById(R.id.wheel_lim).findViewById(R.id.wheel_row_remark)).getText().toString()); assertEquals(View.GONE, a.findViewById(R.id.wheel_star).findViewById(R.id.wheel_row_remark).getVisibility()); }
}
