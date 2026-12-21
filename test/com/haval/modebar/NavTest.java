package com.haval.modebar;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
import android.content.SharedPreferences; import android.os.Looper; import android.os.SystemClock; import android.view.*; import android.widget.*; import java.time.Duration; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NavTest {
    ModeBarTest t = new ModeBarTest();
    @Before public void up() { t.up(); }
    @After public void down() { SystemIcons.source = null; }
    SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    NavControls nav() { return t.s.navControls(); }
    List<Integer> actions() { return ((ShadowAccessibilityService) ModeBarTest.Shadow(t.s)).getGlobalActionsPerformed(); }
    static void touch(View v, int action, float x, float y) { long now = SystemClock.uptimeMillis(); MotionEvent e = MotionEvent.obtain(now, now, action, x, y, 0); v.dispatchTouchEvent(e); e.recycle(); }
    static WindowManager.LayoutParams lp(View v) { return (WindowManager.LayoutParams) v.getLayoutParams(); }
    static void lay(View v) { v.measure(View.MeasureSpec.makeMeasureSpec(lp(v).width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(lp(v).height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, lp(v).width, lp(v).height); }

    @Test public void threeButtonsAreOffByDefaultThenAct() throws Exception {
        t.start(); assertNull(nav().bar()); assertNull(nav().strip()); assertFalse(Prefs.flag(p(), Prefs.NAV_BUTTONS)); assertFalse(Prefs.flag(p(), Prefs.GESTURES));
        p().edit().putBoolean(Prefs.NAV_BUTTONS, true).apply(); t.settle(); NavBarView b = nav().bar(); assertNotNull(b); assertEquals(Arrays.asList(NavItem.values()), b.items());
        assertEquals("855 1018 210 54", lp(b).x + " " + lp(b).y + " " + lp(b).width + " " + lp(b).height); assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, lp(b).type); lay(b);
        for (float x : new float[] {45, 105, 165}) { touch(b, MotionEvent.ACTION_DOWN, x, 27); touch(b, MotionEvent.ACTION_UP, x, 27); }
        assertEquals(Arrays.asList(1, 2, 3), actions());
        touch(b, MotionEvent.ACTION_DOWN, 45, 27); touch(b, MotionEvent.ACTION_MOVE, 165, 27); touch(b, MotionEvent.ACTION_UP, 165, 27); assertEquals("slide off cancels", 3, actions().size());
        p().edit().putString(Prefs.NAV_ORDER, "RECENTS,HOME,BACK").putBoolean(NavItem.BACK.shownKey(), false).putString(Prefs.NAV_DESIGN, "08").putInt(Prefs.NAV_SIZE, 150).putInt(Prefs.NAV_X, 0).putInt(Prefs.NAV_Y, 0).putInt(Prefs.NAV_OPACITY, 50).apply(); t.settle();
        assertEquals(Arrays.asList(NavItem.RECENTS, NavItem.HOME), b.items()); assertEquals("8 8 201 72", lp(b).x + " " + lp(b).y + " " + lp(b).width + " " + lp(b).height); assertEquals(0.5f, b.getAlpha(), 0.01);
        t.car.push(ModeBarTest.CAM, "1"); t.settle(); assertNull(nav().bar()); t.car.push(ModeBarTest.CAM, "0"); t.settle(); assertNotNull(nav().bar());
        p().edit().putBoolean(Prefs.NAV_BUTTONS, false).apply(); t.settle(); assertNull(nav().bar());
    }
    @Test public void gestureHandle() {
        t.start(); p().edit().putBoolean(Prefs.GESTURES, true).apply(); t.settle(); GestureStrip g = nav().strip(); assertNotNull(g); assertNull(nav().bar());
        assertEquals("876 1042 168 38", lp(g).x + " " + lp(g).y + " " + lp(g).width + " " + lp(g).height); lay(g);
        touch(g, MotionEvent.ACTION_DOWN, 84, 30); touch(g, MotionEvent.ACTION_UP, 84, 30); assertTrue("a tap does nothing", actions().isEmpty());
        touch(g, MotionEvent.ACTION_DOWN, 84, 30); touch(g, MotionEvent.ACTION_MOVE, 84, 10); touch(g, MotionEvent.ACTION_MOVE, 86, -60); touch(g, MotionEvent.ACTION_UP, 86, -90); assertEquals(Collections.singletonList(2), actions());
        touch(g, MotionEvent.ACTION_DOWN, 84, 30); touch(g, MotionEvent.ACTION_MOVE, 84, -40); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300)); touch(g, MotionEvent.ACTION_MOVE, 88, -44); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); touch(g, MotionEvent.ACTION_UP, 88, -44); assertEquals(Arrays.asList(2, 3), actions());
        p().edit().putInt(Prefs.GESTURE_LENGTH, 300).putInt(Prefs.GESTURE_THICKNESS, 8).putInt(Prefs.GESTURE_BOTTOM, 0).putInt(Prefs.GESTURE_X, 1000).apply(); t.settle(); assertEquals("1552 1046 360 34", lp(g).x + " " + lp(g).y + " " + lp(g).width + " " + lp(g).height);
        lay(g); android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(360, 34, android.graphics.Bitmap.Config.ARGB_8888); g.draw(new android.graphics.Canvas(bm)); assertTrue(android.graphics.Color.alpha(bm.getPixel(180, 30)) > 200); assertEquals(0, android.graphics.Color.alpha(bm.getPixel(10, 30)));
        p().edit().putBoolean(Prefs.GESTURE_VISIBLE, false).apply(); t.settle(); bm.eraseColor(0); g.draw(new android.graphics.Canvas(bm)); assertEquals("invisible but there", 0, android.graphics.Color.alpha(bm.getPixel(180, 30))); assertSame(g, nav().strip());
    }
    @Test public void navTabSettings() {
        t.start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 3); assertEquals(View.VISIBLE, a.findViewById(R.id.page_nav).getVisibility());
        Switch sw = a.findViewById(R.id.switch_nav_buttons); assertFalse(sw.isChecked()); sw.performClick(); t.settle(); assertNotNull(nav().bar()); assertFalse(((Switch) a.findViewById(R.id.switch_gestures)).isChecked()); assertTrue(((Switch) a.findViewById(R.id.switch_gesture_visible)).isChecked());
        LinearLayout designs = a.findViewById(R.id.nav_designs); assertEquals(5, designs.getChildCount()); for (int i = 0; i < 5; i++) assertEquals(i == 4, designs.getChildAt(i).isSelected()); designs.getChildAt(1).performClick(); assertEquals("02", p().getString(Prefs.NAV_DESIGN, null)); assertTrue(designs.getChildAt(1).isSelected());
        LinearLayout rows = a.findViewById(R.id.nav_items); assertEquals(3, rows.getChildCount()); assertEquals("Назад", ((CheckBox) rows.getChildAt(0).findViewById(R.id.nav_item_shown)).getText().toString()); assertFalse(rows.getChildAt(0).findViewById(R.id.nav_item_up).isEnabled());
        rows.getChildAt(0).findViewById(R.id.nav_item_down).performClick(); assertEquals("HOME,BACK,RECENTS", p().getString(Prefs.NAV_ORDER, null)); assertEquals("Домой", ((CheckBox) rows.getChildAt(0).findViewById(R.id.nav_item_shown)).getText().toString());
        ((CheckBox) rows.getChildAt(2).findViewById(R.id.nav_item_shown)).performClick(); t.settle(); assertEquals(Arrays.asList(NavItem.HOME, NavItem.BACK), nav().bar().items());
        assertEquals("100%", ((TextView) a.findViewById(R.id.slider_nav_y).findViewById(R.id.slider_value)).getText().toString()); assertEquals("108 px", ((TextView) a.findViewById(R.id.slider_gesture_length).findViewById(R.id.slider_value)).getText().toString());
        a.findViewById(R.id.slider_nav_size).findViewById(R.id.slider_more).performClick(); assertEquals(105, Prefs.number(p(), Prefs.NAV_SIZE)); a.findViewById(R.id.nav_reset).performClick(); assertEquals(100, Prefs.number(p(), Prefs.NAV_SIZE)); assertEquals("100%", ((TextView) a.findViewById(R.id.slider_nav_size).findViewById(R.id.slider_value)).getText().toString());
    }
    @Test public void shortcutIconsFromSystemUi() {
        Set<String> asked = new HashSet<>(); SystemIcons.source = file -> { asked.add(file); return file.startsWith("ic_dock_360") ? null : new android.graphics.drawable.ColorDrawable(file.endsWith("_pressed") ? 0xFF112233 : 0xFF445566); };
        ModeBarTest.apps(); t.start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 1); ViewGroup rows = a.findViewById(R.id.menu_buttons);
        assertEquals(View.GONE, rows.getChildAt(3).findViewById(R.id.button_pick_icon).getVisibility()); p().edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").apply(); a.finish(); a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); rows = a.findViewById(R.id.menu_buttons);
        View pick = rows.getChildAt(3).findViewById(R.id.button_pick_icon); assertEquals(View.VISIBLE, pick.getVisibility()); assertEquals("Значок…", ((TextView) pick).getText().toString()); assertEquals("Заводской значок", ((ToggleButton) rows.getChildAt(3).findViewById(R.id.button_factory_icon)).getTextOff().toString());
        pick.performClick(); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); GridLayout grid = (GridLayout) ((ScrollView) ((ViewGroup) d.findViewById(android.R.id.custom)).getChildAt(0)).getChildAt(0);
        assertEquals("app + 9 menu drawings (no 360 here)", 10, grid.getChildCount()); assertEquals("Значок приложения", ((TextView) grid.getChildAt(0)).getText().toString()); assertTrue(grid.getChildAt(0).isSelected()); assertEquals("Навигация", ((TextView) grid.getChildAt(6)).getText().toString());
        grid.getChildAt(6).performClick(); assertFalse(d.isShowing()); assertEquals("navigation", Prefs.menuIcon(p(), MenuButton.NAVIGATION)); t.settle();
        t.smb().show(ModeBarTest.dock()); ImageView c = (ImageView) t.covers().get(MenuButton.NAVIGATION); assertTrue(c.getDrawable() instanceof android.graphics.drawable.StateListDrawable); assertEquals(0, c.getPaddingLeft()); assertNull(c.getForeground());
        ToggleButton f = rows.getChildAt(3).findViewById(R.id.button_factory_icon); f.performClick(); assertNull(Prefs.menuIcon(p(), MenuButton.NAVIGATION)); t.smb().show(ModeBarTest.dock()); assertNull(((ImageView) t.covers().get(MenuButton.NAVIGATION)).getDrawable());
        assertTrue(asked.contains("ic_dock_navigation_normal"));
        pick.performClick(); d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); grid = (GridLayout) ((ScrollView) ((ViewGroup) d.findViewById(android.R.id.custom)).getChildAt(0)).getChildAt(0); grid.getChildAt(1).performClick(); assertFalse(f.isChecked()); assertEquals("task", Prefs.menuIcon(p(), MenuButton.NAVIGATION));
        a.findViewById(R.id.menu_factory).performClick(); assertNull(Prefs.menuIcon(p(), MenuButton.NAVIGATION)); assertNull(Prefs.menuApp(p(), MenuButton.NAVIGATION));
    }
}
