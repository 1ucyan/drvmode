package com.haval.modebar;
import static org.junit.Assert.*;
import android.graphics.*; import android.view.*; import android.widget.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;

/** 2.29: the braking before the modes and its tap, minus and plus everywhere, words under the temperatures, the first stones. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V229Test {
    FloatTest f = new FloatTest(); V217Test w = f.w; ModeBarTest t = w.t;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static android.content.SharedPreferences p() { return FloatTest.p(); }
    int left(BarPrefs r) { return r == BarPrefs.MODES ? ModeBarTest.x(t.lp()) : ModeBarTest.x(w.at(r)); }
    int right(BarPrefs r) { return left(r) + (r == BarPrefs.MODES ? t.lp() : w.at(r)).width; }

    @Test public void theBrakingStandsBeforeTheModes() throws Exception {
        t.start(); w.show(CarButton.STEER); int alone = left(BarPrefs.MODES), end = right(BarPrefs.STEER); w.show(CarButton.STEER, CarButton.BRAKE); assertEquals("where the modes were", alone, left(BarPrefs.BRAKE)); int one = w.at(BarPrefs.BRAKE).width; assertEquals(alone + one, left(BarPrefs.MODES)); assertEquals(end + one, right(BarPrefs.STEER)); assertEquals(t.lp().height, w.at(BarPrefs.BRAKE).height);
        MainActivity a = V210Test.open(); SeekBar space = a.findViewById(R.id.slider_position).findViewById(R.id.slider_bar); assertEquals("the slider tells the space before the braking", one, space.getProgress()); p().edit().putInt("indent", 90).putInt("gap", 6).apply(); t.settle(); assertEquals(alone - one + 90, left(BarPrefs.BRAKE)); assertEquals(right(BarPrefs.BRAKE) + 6, left(BarPrefs.MODES)); assertEquals(right(BarPrefs.MODES) + 6, left(BarPrefs.STEER));
        android.content.SharedPreferences.Editor none = p().edit(); for (String k : BarPrefs.MODES.shownKeys()) none.putBoolean(k, false); none.apply(); t.settle(); assertEquals("without any mode", right(BarPrefs.BRAKE) + 6, left(BarPrefs.STEER)); assertEquals(alone - one + 90, left(BarPrefs.BRAKE));
        none = p().edit(); for (String k : BarPrefs.MODES.shownKeys()) none.putBoolean(k, true); none.putBoolean("seat_visible", true).apply(); t.settle(); assertEquals("behind another row the same", ModeBarTest.x(V27Test.seatParams(t)) + V27Test.seatParams(t).width + 90, left(BarPrefs.BRAKE)); p().edit().putBoolean("visible", false).apply(); t.settle(); assertEquals("the modes' switch is its own too", View.GONE, w.row(BarPrefs.BRAKE).getVisibility());
    }
    @Test public void theTapIsASetting() throws Exception {
        t.start(); MainActivity a = V210Test.open(); Switch s = a.findViewById(R.id.brake_tap); assertEquals("Включать одиночным нажатием", s.getText().toString()); assertFalse("off at first", s.isChecked()); w.show(CarButton.BRAKE); View b = w.cell(CarButton.BRAKE, 0); w.push(V227Test.BRAKE, "0"); w.v.sets(); b.performClick(); w.v.settle(); assertTrue(w.v.sets().isEmpty()); assertEquals("Чтобы включить экстренное торможение, коснитесь и подержите", V27Test.toast());
        s.performClick(); b.performClick(); w.v.settle(); assertEquals(V227Test.one(V227Test.BRAKE + "=1"), w.v.sets()); w.push(V227Test.BRAKE, "1"); b.performClick(); w.v.settle(); assertTrue("never off by a tap", w.v.sets().isEmpty()); w.push(V227Test.BRAKE, "-1"); b.performClick(); w.v.settle(); assertTrue(w.v.sets().isEmpty()); assertTrue(V27Test.toast(), V27Test.toast().contains("Экстренное торможение"));
    }
    @Test public void allStepsLookLikeTheSound() throws Exception {
        t.start(); w.show(CarButton.TEMP_DRIVER, CarButton.TEMP_PASSENGER, CarButton.FAN, CarButton.VOLUME_MEDIA); for (CarButton b : new CarButton[] {CarButton.TEMP_DRIVER, CarButton.TEMP_PASSENGER, CarButton.FAN, CarButton.VOLUME_MEDIA}) { assertEquals(3, b.icons.length); assertEquals(R.drawable.ic_car_minus, ModeBarTest.shown((ImageView) w.cell(b, 0))); assertEquals(R.drawable.ic_car_plus, ModeBarTest.shown((ImageView) w.cell(b, 2))); assertEquals(w.cell(CarButton.VOLUME_MEDIA, 1).getLayoutParams().width, w.cell(b, 1).getLayoutParams().width); }
        assertEquals("вод", w.cell(CarButton.TEMP_DRIVER, 1).mark()); assertEquals("пас", w.cell(CarButton.TEMP_PASSENGER, 1).mark()); assertNull(w.cell(CarButton.FAN, 1).mark()); assertEquals(R.drawable.ic_car_fan, ModeBarTest.shown((ImageView) w.cell(CarButton.FAN, 1)));
    }
    @Test public void theFirstStones() throws Exception {
        t.start(); p().edit().putBoolean(Prefs.FLOAT_MENU, true).apply(); t.settle(); FloatTest.open(t); assertEquals("nine and the way back", 11, f.items().size()); List<String> ids = new ArrayList<>(); for (Stone s : Stone.chosen(p())) ids.add(s.id); assertEquals(Arrays.asList("TEMP_DRIVER", "page_volume", "page_radio", "page_apps", "VOLUME_MEDIA", "page_modes", "AUTO", "page_seats", "HEAT_WHEEL"), ids);
        float[] seat = FloatTest.place(t, f.stone(7)), mode = FloatTest.place(t, f.stone(5)), heat = FloatTest.place(t, f.stone(8)); assertTrue("as on the picture, from left to right on top", seat[0] < mode[0] && mode[0] < heat[0] && heat[1] < 200); p().edit().putString(Prefs.FLOAT_STONES, "AUTO").apply(); assertEquals("what the user has chosen stays", "AUTO", Stone.chosen(p())[0].id);
    }
    @Test public void twoButtonsInOneRow() throws Exception {
        t.start(); MainActivity a = V210Test.open(); ModeBarTest.tab(a, 8); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); ModeBarTest.lay(root, 1792, 1020); Button h = a.findViewById(R.id.float_hidden), b = a.findViewById(R.id.float_widget); assertSame(h.getParent(), b.getParent()); assertEquals(h.getTop(), b.getTop()); assertEquals(h.getWidth(), b.getWidth(), 1); assertTrue(h.getRight() <= b.getLeft()); assertEquals("Показывать во всех приложениях", h.getText().toString());
        ViewGroup update = (ViewGroup) a.findViewById(R.id.update_check_main).getParent().getParent(); int buttons = 0; for (int i = 0; i < update.getChildCount(); i++) buttons += update.getChildAt(i) instanceof Button && !(update.getChildAt(i) instanceof Switch) ? 1 : 0; assertEquals("no third button", 0, buttons);
    }
}
