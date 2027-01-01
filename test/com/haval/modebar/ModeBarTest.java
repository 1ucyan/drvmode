package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.graphics.*; import android.os.*; import android.provider.Settings; import android.view.*; import android.widget.*;
import java.io.*; import java.lang.reflect.*; import java.time.Duration; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ModeBarTest {
    @Implements(value = ServiceManager.class, isInAndroidSdk = false) public static class Services extends ShadowServiceManager {
        static IBinder adapter, hardkey;
        @Implementation protected static IBinder getService(String n) { return n.equals("gwm_adapter") ? adapter : n.equals("hardkey_service") ? hardkey : ShadowServiceManager.getService(n); }
    }
    static { Thread.setDefaultUncaughtExceptionHandler((th, e) -> { e.printStackTrace(); Runtime.getRuntime().halt(3); }); }
    static final String DM = "car.drive_setting.drive_mode", CAM = "sys.avm.preview_status";
    static final DriveMode[] M = CarModel.F7.modes.toArray(new DriveMode[0]);
    FakeAdapter car; org.robolectric.android.controller.ServiceController<ModeBarService> ctl; ModeBarService s;

    static ShadowLooper shadowOf(Looper l) { return org.robolectric.shadow.api.Shadow.extract(l); }
    static ShadowApplication shadowOf(android.app.Application a) { return org.robolectric.shadow.api.Shadow.extract(a); }
    static Object get(Object o, String f) { try { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); } catch (Exception e) { throw new RuntimeException(e); } }
    void settle() { HandlerThread t = (HandlerThread) get(get(s, "vehicle"), "thread"); for (int i = 0; i < 4; i++) { if (t.getLooper() != null) shadowOf(t.getLooper()).idle(); shadowOf(Looper.getMainLooper()).idle(); } }
    void pass(long ms) { HandlerThread t = (HandlerThread) get(get(s, "vehicle"), "thread"); shadowOf(t.getLooper()).idleFor(Duration.ofMillis(ms)); settle(); }
    LinearLayout bar() { return (LinearLayout) get(get(s, "modes"), "bar"); }
    /** A window's left edge on the 1920 px screen, whichever edge it counts from. */
    static int x(WindowManager.LayoutParams p) { return (p.gravity & Gravity.RIGHT) == Gravity.RIGHT ? 1920 - p.x - p.width : p.x; }
    WindowManager.LayoutParams lp() { return (WindowManager.LayoutParams) get(get(get(s, "modes"), "window"), "params"); }
    String active() { StringBuilder b = new StringBuilder(); for (int i = 0; i < 6; i++) { ImageView v = (ImageView) bar().getChildAt(i); assertEquals(v.isSelected(), v.getImageAlpha() == 255); if (v.isSelected()) b.append(M[i]); } return b.toString(); }
    void inset(int top) throws Exception { Method m = ModeBarService.class.getDeclaredMethod("onPanelInset", int.class); m.setAccessible(true); m.invoke(s, top); }
    void start() { ctl = Robolectric.buildService(ModeBarService.class).create(); s = ctl.get(); s.onServiceConnected(); settle(); }
    void tap(int i) { assertTrue(bar().getChildAt(i).performClick()); }

    @Before public void up() { RuntimeEnvironment.getApplication().getSharedPreferences("first", 0).edit().putBoolean("service_asked", true).commit(); Updater.replace(new Updater(RuntimeEnvironment.getApplication(), "http://127.0.0.1:1/")); car = new FakeAdapter(); car.cache.put(DM, "0"); car.cache.put(CAM, "0"); Services.adapter = car; Services.hardkey = null; Prefs.of(RuntimeEnvironment.getApplication()).edit().putBoolean(Prefs.MENU_BUTTON, true).apply(); }
    @After public void down() { if (ctl != null) { ctl.destroy(); assertNull(ModeBarService.running()); } }

    @Test public void windowAndInitialMode() {
        start(); assertEquals("NORMAL", active()); assertEquals(6, bar().getChildCount()); assertEquals(View.VISIBLE, bar().getVisibility());
        assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, lp().type);
        assertEquals(0, lp().flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        assertTrue((lp().flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
        assertEquals(128 + lp().width / 6, x(lp()));
    }
    @Test public void everyButtonSendsItsOwnCodeExactlyLikeDriveMod() throws Exception {
        start(); String[] codes = {"0", "1", "2", "3", "4", "6"}; car.cache.put(DM, "x");
        for (int i = 0; i < 6; i++) { tap(i); assertEquals(M[i].name(), active()); settle(); assertEquals(M[i].name(), active()); assertEquals(DM + "=" + codes[i], car.sets.get(i)); }
        pass(5000); assertNull(ShadowToast.getLatestToast()); assertEquals("OFF_ROAD", active());
        // The other app's classes are only on the developer's machine (RT/out), never in the repository.
        Class<?> manager; try { manager = Class.forName("com.haval.akppmodes.car.CarModeManager"); } catch (ClassNotFoundException e) { System.out.println("DriveMod classes not found, comparison skipped"); return; }
        FakeAdapter ref = new FakeAdapter(); Services.adapter = ref; Class<?> modes = Class.forName("com.haval.akppmodes.car.DrivingMode");
        Object drivemod = manager.getConstructor(Context.class).newInstance(s); Method apply = manager.getMethod("applyMode", modes); for (Object m : modes.getEnumConstants()) apply.invoke(drivemod, m);
        assertEquals(6, ref.rawSets.size()); for (int i = 0; i < 6; i++) assertArrayEquals(ref.rawSets.get(i), car.rawSets.get(i));
    }
    @Test public void followsChangesMadeElsewhere() throws Exception {
        start(); car.push(DM, "3"); settle(); assertEquals("SNOW", active()); car.push(DM, "404"); settle(); assertEquals("", active()); car.push(DM, "1"); settle(); assertEquals("SPORT", active());
    }
    @Test public void refusedAndIgnoredCommandsGoBack() {
        start(); car.denyWrite = true; tap(1); assertEquals("SPORT", active()); settle(); assertEquals("NORMAL", active()); assertEquals("Автомобиль не принял команду «Спорт»", ShadowToast.getTextOfLatestToast());
        car.denyWrite = false; car.carObeys = false; tap(4); settle(); assertEquals("SAND", active());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3900)); assertEquals("SAND", active());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200)); assertEquals("NORMAL", active()); assertEquals("Режим «Песок» не включился", ShadowToast.getTextOfLatestToast());
    }
    @Test public void quickTapsKeepTheLastOne() throws Exception {
        start(); car.carObeys = false; tap(1); tap(2); settle(); assertEquals("ECO", active());
        car.push(DM, "1"); settle(); assertEquals("ECO", active()); car.push(DM, "2"); settle(); assertEquals("ECO", active());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6)); assertNull(ShadowToast.getLatestToast()); assertEquals("ECO", active());
    }
    @Test public void tapOnActiveModeIsQuiet() { start(); car.carObeys = false; tap(0); settle(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6)); assertNull(ShadowToast.getLatestToast()); assertEquals("NORMAL", active()); }
    @Test public void lateAndRestartedAdapter() throws Exception {
        Services.adapter = null; start(); assertFalse(s.isLinked()); assertEquals("", active()); tap(1); settle(); assertEquals("Нет связи с автомобилем", ShadowToast.getTextOfLatestToast());
        Services.adapter = car; pass(3000); assertTrue(s.isLinked()); assertEquals("NORMAL", active());
        FakeAdapter next = new FakeAdapter(); next.cache.put(DM, "2"); IBinder.DeathRecipient d = car.death; Services.adapter = null; d.binderDied(); settle(); assertFalse(s.isLinked()); assertEquals("", active());
        pass(3000); Services.adapter = next; pass(3000); assertTrue(s.isLinked()); assertEquals("ECO", active()); next.push(DM, "4"); settle(); assertEquals("SAND", active());
        assertEquals("mode and camera, then power, both memory names, the wheel, the gear, the sound, place 4, the comfort entry, the cruise, the radio and every car function one by one", 10 + Radio.KEYS.length + CarButton.keys().size(), next.listeners.size()); s.onDestroy(); HandlerThread t = (HandlerThread) get(get(s, "vehicle"), "thread"); t.join(3000); assertEquals(0, next.listeners.size()); ctl = null;
    }
    @Test public void hidesWithCameraPanelAndSwitch() throws Exception {
        start(); SharedPreferences p = Prefs.of(s);
        car.push(CAM, "1"); settle(); assertEquals(View.GONE, bar().getVisibility()); p.edit().putBoolean(Prefs.HIDE_CAMERA, false).apply(); settle(); assertEquals(View.VISIBLE, bar().getVisibility()); p.edit().remove(Prefs.HIDE_CAMERA).apply(); settle(); assertEquals(View.GONE, bar().getVisibility()); car.push(CAM, "0"); settle(); assertEquals(View.VISIBLE, bar().getVisibility());
        inset(0); assertEquals(View.VISIBLE, bar().getVisibility()); inset(60); assertEquals(60, lp().height); assertEquals(52 * 6, lp().width); assertEquals(180, x(lp())); ImageView f = (ImageView) bar().getChildAt(0); assertEquals(30, 60 - f.getPaddingTop() - f.getPaddingBottom()); assertEquals(30, 52 - f.getPaddingLeft() - f.getPaddingRight());
        inset(0); assertEquals(View.GONE, bar().getVisibility()); p.edit().putBoolean(Prefs.HIDE_FULLSCREEN, false).apply(); settle(); assertEquals(View.VISIBLE, bar().getVisibility()); inset(60);
        p.edit().putBoolean(Prefs.VISIBLE, false).apply(); settle(); assertEquals(View.GONE, bar().getVisibility()); p.edit().putBoolean(Prefs.VISIBLE, true).putInt(Prefs.HEIGHT, 40).putInt(Prefs.BUTTON_WIDTH, 200).putInt(Prefs.INDENT, 5000).apply(); settle();
        assertEquals(40, lp().height); assertEquals(480, lp().width); assertEquals(1440, x(lp()));
    }
    @Test public void checkboxesChooseTheButtons() throws Exception {
        start(); int one = lp().width / 6; MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); GridLayout g = a.findViewById(R.id.modes); assertEquals(6, g.getChildCount());
        String[] names = {"Обычный", "Спорт", "Эко", "Снег", "Песок", "Бездорожье"}; for (int i = 0; i < 6; i++) { CheckBox c = (CheckBox) g.getChildAt(i); assertEquals(names[i], c.getText().toString()); assertTrue(c.isChecked()); }
        for (int i : new int[] {2, 4}) g.getChildAt(i).performClick(); settle();
        for (int i = 0; i < 6; i++) assertEquals(i == 2 || i == 4 ? View.GONE : View.VISIBLE, bar().getChildAt(i).getVisibility());
        assertEquals(one * 4, lp().width); assertEquals(128 + one, x(lp())); tap(5); settle(); assertEquals(DM + "=6", car.sets.get(0)); assertEquals("OFF_ROAD", active());
        car.push(DM, "2"); settle(); tap(1); settle(); assertEquals("SPORT", active());
        for (int i : new int[] {0, 1, 3, 5}) g.getChildAt(i).performClick(); settle(); assertEquals(View.GONE, bar().getVisibility());
        g.getChildAt(3).performClick(); settle(); assertEquals(View.VISIBLE, bar().getVisibility()); assertEquals(one, lp().width); a.finish();
        MainActivity again = Robolectric.buildActivity(MainActivity.class).setup().get(); GridLayout g2 = again.findViewById(R.id.modes); for (int i = 0; i < 6; i++) assertEquals(i == 3, ((CheckBox) g2.getChildAt(i)).isChecked());
        assertEquals("версия 3.2", ((TextView) again.findViewById(R.id.version)).getText().toString()); assertEquals("no version in the name", "OneTap", again.getPackageManager().getApplicationLabel(again.getApplicationInfo()));
    }
    static void lay(View v, int w, int h) { v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h); }
    @Test public void gapStandsOnlyBetweenShownButtons() throws Exception {
        start(); inset(60); SharedPreferences p = Prefs.of(s); assertEquals(312, lp().width); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); View row = a.findViewById(R.id.slider_gap);
        assertEquals("0 px", ((TextView) row.findViewById(R.id.slider_value)).getText().toString()); row.findViewById(R.id.slider_less).performClick(); for (int i = 0; i < 20; i++) row.findViewById(R.id.slider_more).performClick(); settle();
        assertEquals("20 px", ((TextView) row.findViewById(R.id.slider_value)).getText().toString()); assertEquals(52 * 6 + 20 * 5, lp().width); lay(bar(), lp().width, 60);
        for (int i = 0; i < 6; i++) { assertEquals(72 * i, bar().getChildAt(i).getLeft()); assertEquals(52, bar().getChildAt(i).getWidth()); assertEquals(60, bar().getChildAt(i).getHeight()); }
        p.edit().putBoolean(M[0].shownKey(), false).putBoolean(M[3].shownKey(), false).putBoolean(M[5].shownKey(), false).apply(); settle(); assertEquals(52 * 3 + 40, lp().width); lay(bar(), lp().width, 60);
        assertEquals(0, bar().getChildAt(1).getLeft()); assertEquals(72, bar().getChildAt(2).getLeft()); assertEquals(144, bar().getChildAt(4).getLeft()); assertEquals(lp().width, bar().getChildAt(4).getRight());
        p.edit().putBoolean(M[1].shownKey(), false).putBoolean(M[2].shownKey(), false).apply(); settle(); assertEquals(52, lp().width); p.edit().putBoolean(M[4].shownKey(), false).apply(); settle(); assertEquals(0, lp().width); assertEquals(View.GONE, bar().getVisibility());
        a.findViewById(R.id.reset).performClick(); settle(); assertEquals(0, Prefs.number(p, Prefs.GAP));
    }
    @Test public void settingsAreCentredAndFitTheWindow() throws Exception {
        for (boolean on : new boolean[] {false, true}) { if (on) { allow(); start(); } MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); lay(root, 1792, 1020);
            View tabs = (View) a.findViewById(R.id.tabs).getParent(), column = ((ViewGroup) root).getChildAt(1); assertEquals("tabs next to the sections", tabs.getRight() + 20, column.getLeft()); assertEquals("both in the middle", 1792, tabs.getLeft() + column.getRight(), 1); assertEquals(860, column.getWidth()); System.out.println("modes scroll " + a.findViewById(R.id.page_modes).canScrollVertically(1)); tab(a, 7); lay(root, 1792, 1020); View page = a.findViewById(R.id.page_dock); assertEquals(860, page.getLeft() + page.getRight(), 1); assertEquals(860, page.getWidth());
            for (int p = 0; p < 13; p++) { tab(a, p); lay(root, 1792, 1020); int[] ids = {R.id.page_modes, R.id.page_seats, R.id.page_climate, R.id.page_heat, R.id.page_light, R.id.page_sound, R.id.page_shortcuts, R.id.page_dock, R.id.page_float, R.id.page_nav, R.id.page_wheel, R.id.page_app, R.id.page_debug}; for (int q = 0; q < 13; q++) assertEquals(p == q ? View.VISIBLE : View.GONE, a.findViewById(ids[q]).getVisibility()); } System.out.println("list " + a.findViewById(R.id.apps_list).getWidth() + "x" + a.findViewById(R.id.apps_list).getHeight()); a.finish(); }
    }
    @Test public void menuRowsOpenTheirSections() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); lay(root, 1792, 1020); ViewGroup tabs = a.findViewById(R.id.tabs);
        int[] names = {R.string.tab_modes, R.string.tab_seats, R.string.tab_climate, R.string.tab_heat, R.string.tab_light, R.string.tab_sound, R.string.tab_shortcuts, R.string.tab_dock, R.string.tab_float, R.string.tab_nav, R.string.tab_wheel, R.string.tab_app, R.string.tab_debug}, pages = {R.id.page_modes, R.id.page_seats, R.id.page_climate, R.id.page_heat, R.id.page_light, R.id.page_sound, R.id.page_shortcuts, R.id.page_dock, R.id.page_float, R.id.page_nav, R.id.page_wheel, R.id.page_app, R.id.page_debug};
        assertFalse("the last one is hidden", shownTab(a, R.string.tab_debug)); for (int k = 0; k < tabs.getChildCount(); k++) if (tabs.getChildAt(k).getVisibility() == View.VISIBLE) assertTrue("without scrolling", tabs.getChildAt(k).getBottom() <= 1020); ((SideTabs) (View) tabs).setShown(12, true); lay(root, 1792, 1020);
        for (int i = 12; i >= 0; i--) { View row = null; for (int k = 0; k < tabs.getChildCount(); k++) if (a.getString(names[i]).contentEquals(String.valueOf(tabs.getChildAt(k).getContentDescription()))) row = tabs.getChildAt(k);
            assertTrue(row.getHeight() >= 50 && row.getBottom() <= tabs.getHeight()); TextView name = (TextView) ((ViewGroup) row).getChildAt(1); row.performClick(); lay(root, 1792, 1020); assertEquals(1, name.getLineCount()); assertTrue(row.isSelected()); assertEquals(View.VISIBLE, a.findViewById(pages[i]).getVisibility()); }
        a.finish();
    }
    @Test public void shortcutsTableShowsBothApps() {
        apps(); start(); SharedPreferences p = Prefs.of(s); install("ru.long", "Очень длинное название приложения для навигации", false, true);
        p.edit().putString(MenuButton.NAVIGATION.appKey(), "ru.long").putString(MenuButton.NAVIGATION.longAppKey(), "com.seena.app").putBoolean(MenuButton.NAVIGATION.factoryIconKey(), true).putString(MenuButton.CAR.longAppKey(), "ru.maps").apply();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); tab(a, 6); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); lay(root, 1792, 1020); ViewGroup rows = a.findViewById(R.id.menu_buttons); View row = rows.getChildAt(3), car = rows.getChildAt(1);
        assertEquals("Seena", text(row, R.id.button_long)); assertTrue("room for the name", row.findViewById(R.id.button_app).getWidth() >= 170); assertEquals(View.VISIBLE, row.findViewById(R.id.button_app_icon).getVisibility()); assertEquals("Заводское действие", text(car, R.id.button_app)); assertEquals("Карты", text(car, R.id.button_long));
        for (int i = 0; i < 6; i++) assertEquals(i == 1 || i == 3 ? View.VISIBLE : View.INVISIBLE, rows.getChildAt(i).findViewById(R.id.button_reset).getVisibility()); assertFalse("fits without scrolling", a.findViewById(R.id.page_shortcuts).canScrollVertically(1));
        row.findViewById(R.id.button_reset).performClick(); settle(); assertNull(Prefs.menuApp(p, MenuButton.NAVIGATION)); assertNull(Prefs.menuLongApp(p, MenuButton.NAVIGATION)); assertFalse(Prefs.hasFactoryIcon(p, MenuButton.NAVIGATION)); assertEquals("only this button", "ru.maps", Prefs.menuLongApp(p, MenuButton.CAR)); assertEquals("Ничего", text(row, R.id.button_long)); assertTrue(a.findViewById(R.id.menu_factory).isEnabled());
        car.findViewById(R.id.button_reset).performClick(); assertFalse(a.findViewById(R.id.menu_factory).isEnabled());
    }
    static String text(View v, int id) { return ((TextView) v.findViewById(id)).getText().toString(); }
    ImageView mb() { return (ImageView) get(get(s, "corner"), "button"); }
    WindowManager.LayoutParams mlp() { return (WindowManager.LayoutParams) get(get(s, "corner"), "params"); }
    static String policy() { return Settings.Global.getString(RuntimeEnvironment.getApplication().getContentResolver(), "policy_control"); }
    @Test public void menuButtonHidesAndShowsTheSideMenu() throws Exception {
        allow(); start(); inset(60); assertEquals(128, x(mlp())); assertEquals(256 + lp().width / 6, x(lp())); assertEquals(0, mlp().y); assertEquals(128, mlp().width); assertEquals(60, mlp().height); assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, mlp().type);
        assertEquals(Gravity.TOP | Gravity.RIGHT, mlp().gravity); assertEquals("Скрыть боковое меню", mb().getContentDescription()); assertNull(policy());
        inset(0); assertEquals(View.VISIBLE, mb().getVisibility()); mb().performClick(); settle(); assertEquals("immersive.navigation=apps", policy()); assertEquals(View.GONE, mb().getVisibility());
        inset(60); assertEquals(View.VISIBLE, mb().getVisibility()); assertEquals("Показать боковое меню", mb().getContentDescription()); mb().performClick(); settle(); assertEquals("", policy());
        mb().performClick(); settle(); car.push(CAM, "1"); settle(); assertEquals(View.GONE, mb().getVisibility()); car.push(CAM, "0"); settle(); assertEquals(View.VISIBLE, mb().getVisibility()); shade(true); assertEquals(View.GONE, mb().getVisibility()); shade(false); assertEquals("immersive.navigation=apps", policy());
        Prefs.of(s).edit().putBoolean(Prefs.MENU_BUTTON, false).apply(); settle(); assertEquals("", policy()); assertEquals(View.GONE, mb().getVisibility()); Prefs.of(s).edit().putBoolean(Prefs.MENU_BUTTON, true).apply(); settle(); assertEquals(View.VISIBLE, mb().getVisibility());
        mb().performClick(); assertEquals("immersive.navigation=apps", policy()); assertNull(ShadowToast.getLatestToast()); ctl.destroy(); ctl = null; assertEquals("", policy());
    }
    static void put(String v) { Settings.Global.putString(RuntimeEnvironment.getApplication().getContentResolver(), "policy_control", v); }
    @Test public void menuComesBackAfterRebootAndOtherRulesStay() {
        allow(); put("immersive.status=com.a,com.b:immersive.navigation=*"); start(); assertEquals("immersive.status=com.a,com.b", policy());
        mb().performClick(); assertEquals("immersive.status=com.a,com.b:immersive.navigation=apps", policy()); mb().performClick(); assertEquals("immersive.status=com.a,com.b", policy());
    }
    static void install(String pkg, String label, boolean system, boolean screen) {
        ShadowPackageManager pm = Shadow(RuntimeEnvironment.getApplication().getPackageManager()); android.content.pm.PackageInfo i = new android.content.pm.PackageInfo(); i.packageName = pkg; i.applicationInfo = new android.content.pm.ApplicationInfo(); i.applicationInfo.packageName = pkg; i.applicationInfo.name = label; i.applicationInfo.nonLocalizedLabel = label; i.applicationInfo.flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED | (system ? android.content.pm.ApplicationInfo.FLAG_SYSTEM : 0); pm.installPackage(i); pm.setApplicationIcon(pkg, new android.graphics.drawable.ColorDrawable(0xFF3080FF));
        if (screen) { ComponentName c = new ComponentName(pkg, pkg + ".Main"); pm.addActivityIfNotPresent(c); IntentFilter f = new IntentFilter(Intent.ACTION_MAIN); f.addCategory(Intent.CATEGORY_LAUNCHER); try { pm.addIntentFilterForActivity(c, f); } catch (Exception e) { throw new RuntimeException(e); } }
    }
    static <T> T Shadow(Object o) { return org.robolectric.shadow.api.Shadow.extract(o); }
    /** Some apps, and nothing on the button "home": what it has at first is looked at in V228Test. */
    static void apps() { Prefs.of(RuntimeEnvironment.getApplication()).edit().putString(MenuButton.HOME.longAppKey(), "").apply(); install("com.seena.app", "Seena", false, true); install("ru.maps", "Карты", false, true); install("com.gwm.app.hvac", "Климат", true, false); install("com.gwm.radio", "Радио", true, true); }
    void open(String pkg, String cls) { android.view.accessibility.AccessibilityEvent e = android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED); e.setPackageName(pkg); e.setClassName(cls); s.onAccessibilityEvent(e); settle(); }
    boolean hiddenIcon() { return "Показать боковое меню".contentEquals(mb().getContentDescription()); }
    @Test public void listedAppsHideTheMenuAndTheButtonOverridesUntilLeaving() {
        allow(); apps(); put("immersive.navigation=com.seena.app"); start(); assertEquals("immersive.navigation=com.seena.app", policy()); assertEquals(Collections.singleton("com.seena.app"), Prefs.menuHiddenIn(Prefs.of(s)));
        open("com.gwm.radio", "com.gwm.radio.Main"); assertFalse(hiddenIcon()); open("com.seena.app", "com.seena.app.Main"); assertTrue(hiddenIcon()); open("com.gwm.radio", "android.app.Dialog"); assertTrue(hiddenIcon());
        mb().performClick(); assertEquals("", policy()); assertFalse(hiddenIcon()); mb().performClick(); assertEquals("immersive.navigation=com.seena.app", policy()); assertTrue(hiddenIcon()); mb().performClick();
        open("ru.maps", "ru.maps.Main"); assertEquals("immersive.navigation=com.seena.app", policy()); assertFalse(hiddenIcon());
        mb().performClick(); assertEquals("immersive.navigation=apps", policy()); open("com.seena.app", "com.seena.app.Main"); assertTrue(hiddenIcon()); mb().performClick(); assertEquals("", policy()); open("ru.maps", "ru.maps.Main"); assertFalse(hiddenIcon()); assertEquals("immersive.navigation=com.seena.app", policy());
        Prefs.of(s).edit().putBoolean(Prefs.MENU_HIDDEN_EVERYWHERE, true).apply(); settle(); assertEquals("immersive.navigation=apps", policy()); assertTrue(hiddenIcon()); mb().performClick(); assertEquals("immersive.navigation=-ru.maps,apps", policy()); open("com.seena.app", "com.seena.app.Main"); assertEquals("immersive.navigation=apps", policy());
        ctl.destroy(); ctl = null; assertEquals("immersive.navigation=com.seena.app", policy());
    }
    static void waitFor(java.util.function.BooleanSupplier ok) throws Exception { for (int i = 0; i < 300 && !ok.getAsBoolean(); i++) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle(); } assertTrue(ok.getAsBoolean()); }
    static String list(ListView l) { StringBuilder b = new StringBuilder(); for (int i = 0; i < l.getCount(); i++) b.append(((Apps.App) l.getItemAtPosition(i)).label).append(' '); return b.toString().replace(RuntimeEnvironment.getApplication().getString(R.string.app_name) + " ", "").trim(); }
    @Test public void appListSearchFiltersAndEverywhere() throws Exception {
        allow(); apps(); start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); tab(a, 7); assertEquals(View.VISIBLE, a.findViewById(R.id.page_dock).getVisibility()); assertEquals(View.GONE, a.findViewById(R.id.page_modes).getVisibility());
        ListView l = a.findViewById(R.id.apps_list); waitFor(() -> l.getCount() >= 4); System.out.println("apps: " + list(l)); assertTrue(list(l).contains("Seena") && list(l).contains("Климат"));
        ToggleButton sys = a.findViewById(R.id.apps_system), usr = a.findViewById(R.id.apps_user); sys.performClick(); assertEquals("Климат Радио", list(l)); sys.performClick(); usr.performClick(); assertEquals("Карты Seena", sorted(list(l))); usr.performClick();
        EditText q = a.findViewById(R.id.apps_search); q.setText("SEENA.app"); assertEquals("Seena", list(l)); q.setText("кАрт"); assertEquals("Карты", list(l)); q.setText("seen"); l.performItemClick(null, 0, 0); settle(); assertEquals("immersive.navigation=com.seena.app", policy()); assertEquals("Отмечено приложений: 1", ((TextView) a.findViewById(R.id.apps_summary)).getText().toString());
        View row = l.getAdapter().getView(0, null, l); assertEquals("com.seena.app", ((TextView) row.findViewById(R.id.app_package)).getText().toString()); assertTrue(((CheckBox) row.findViewById(R.id.app_check)).isChecked());
        q.setText("карты"); l.performItemClick(null, 0, 0); settle(); assertEquals("immersive.navigation=com.seena.app,ru.maps", policy()); l.performItemClick(null, 0, 0); settle(); assertEquals("immersive.navigation=com.seena.app", policy());
        Button all = a.findViewById(R.id.apps_everywhere); assertEquals("Сделать для всех приложений", all.getText().toString()); all.performClick(); settle(); assertEquals("immersive.navigation=apps", policy()); assertFalse(l.getAdapter().isEnabled(0)); all.performClick(); settle(); assertEquals("immersive.navigation=com.seena.app", policy()); assertTrue(l.getAdapter().isEnabled(0));
        a.finish(); MainActivity b = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ListView l2 = b.findViewById(R.id.apps_list); waitFor(() -> l2.getCount() >= 4); assertEquals("com.seena.app", ((Apps.App) l2.getItemAtPosition(0)).packageName);
    }
    @Test public void iconPacks() {
        start(); int[] ids = {R.drawable.ic_drive_02_sport, R.drawable.ic_drive_01_sport, R.drawable.ic_drive_10_sport}; ImageView sport = (ImageView) bar().getChildAt(1); assertEquals(ids[0], shown(sport)); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); LinearLayout p = a.findViewById(R.id.packs); assertEquals(5, p.getChildCount());
        for (int i = 0; i < 5; i++) assertEquals(i == 1, p.getChildAt(i).isSelected()); p.getChildAt(0).performClick(); settle(); assertEquals(ids[1], shown(sport)); p.getChildAt(4).performClick(); settle(); assertEquals(ids[2], shown(sport)); for (int i = 0; i < 5; i++) assertEquals(i == 4, p.getChildAt(i).isSelected());
        assertEquals(6, ((GridLayout) a.findViewById(R.id.modes)).getChildCount()); a.finish(); a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); assertTrue(((LinearLayout) a.findViewById(R.id.packs)).getChildAt(4).isSelected());
        Set<Integer> all = new HashSet<>(); for (IconPack k : IconPack.values()) for (DriveMode m : M) { assertTrue(a.getResources().getResourceEntryName(k.icon(m)).startsWith("ic_drive_" + k.number)); all.add(k.icon(m)); } assertEquals(30, all.size());
    }
    static int shown(ImageView v) { return ((ShadowDrawable) Shadow(v.getDrawable())).getCreatedFromResId(); }
    @Test public void factoryButtonsComeBack() {
        apps(); start(); MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); View f = a.findViewById(R.id.menu_factory); assertFalse(f.isEnabled()); a.finish(); SharedPreferences p = Prefs.of(s); p.edit().putString(MenuButton.CAR.appKey(), "ru.maps").putString(MenuButton.HOME.appKey(), "com.gwm.radio").putStringSet(Prefs.MENU_HIDDEN_IN, Collections.singleton("com.seena.app")).apply(); settle(); smb().show(dock()); assertEquals(2, covers().size());
        a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); f = a.findViewById(R.id.menu_factory); assertTrue(f.isEnabled()); f.performClick(); settle(); smb().show(dock()); assertTrue(covers().isEmpty()); assertFalse(f.isEnabled()); for (MenuButton b : MenuButton.values()) assertNull(Prefs.menuApp(p, b)); assertEquals(1, Prefs.menuHiddenIn(p).size()); assertEquals("Заводское действие", ((TextView) ((ViewGroup) a.findViewById(R.id.menu_buttons)).getChildAt(1).findViewById(R.id.button_app)).getText().toString());
    }
    static String sorted(String v) { return v.equals("Seena Карты") ? "Карты Seena" : v; }
    @SuppressWarnings("unchecked") Map<MenuButton, View> covers() { return (Map<MenuButton, View>) get(get(s, "menuButtons"), "covers"); }
    static SideMenuButtons.MenuLayout dock() { SideMenuButtons.MenuLayout m = new SideMenuButtons.MenuLayout(); m.menu.set(0, 0, 128, 1080); MenuButton[] b = {MenuButton.APPS, MenuButton.CAR, MenuButton.PHONE, null, MenuButton.NAVIGATION, MenuButton.HOME}; for (int i = 0; i < 6; i++) if (b[i] != null) m.buttons.put(b[i], new Rect(0, 60 + 160 * i, 120, 220 + 160 * i)); return m; }
    SideMenuButtons smb() { return (SideMenuButtons) get(s, "menuButtons"); }
    String started() { Intent i = shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity(); return i == null ? null : i.getComponent().getPackageName(); }
    @Test public void replacedButtonsCoverTheFactoryOnes() throws Exception {
        apps(); start(); smb().show(dock()); assertTrue(covers().isEmpty()); Prefs.of(s).edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").apply(); settle(); smb().show(dock()); assertEquals(Collections.singleton(MenuButton.NAVIGATION), covers().keySet());
        View c = covers().get(MenuButton.NAVIGATION); WindowManager.LayoutParams p = (WindowManager.LayoutParams) c.getLayoutParams(); assertEquals("0 700 120 160", p.x + " " + p.y + " " + p.width + " " + p.height); assertEquals("Карты", c.getContentDescription()); while (started() != null); c.performClick(); assertEquals("ru.maps", started());
        Method m = ModeBarService.class.getDeclaredMethod("onFrameLeft", int.class); m.setAccessible(true); int mx = x(mlp()), bx = x(lp()); m.invoke(s, 128); assertEquals(-128, p.x); assertEquals("the corner button stays when the menu comes and goes", mx, x(mlp())); assertEquals(bx, x(lp())); m.invoke(s, 0); assertEquals(0, p.x); assertEquals(mx, x(mlp()));
        Method r = ModeBarService.class.getDeclaredMethod("onFrameRight", int.class); r.setAccessible(true); r.invoke(s, 1800); assertEquals(1800 - 128 - 128, mlp().x); r.invoke(s, 1920); assertEquals(mx, x(mlp()));
        car.push(CAM, "1"); settle(); assertTrue(covers().isEmpty()); car.push(CAM, "0"); settle(); smb().show(dock()); assertEquals(1, covers().size()); smb().show(new SideMenuButtons.MenuLayout()); assertTrue(covers().isEmpty());
        s.sendBroadcast(new Intent("com.android.systemui.intent.action.DOCK_CLICK").putExtra("button", "navi")); s.sendBroadcast(new Intent("com.android.systemui.intent.action.DOCK_CLICK").putExtra("button", "hvac")); s.sendBroadcast(new Intent("com.android.systemui.intent.action.DOCK_CLICK").putExtra("button", "home")); s.sendBroadcast(new Intent("com.android.systemui.intent.action.DOCK_CLICK")); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); assertEquals("ru.maps", started()); assertNull(started());
        Prefs.of(s).edit().putString(MenuButton.NAVIGATION.appKey(), "gone.app").apply(); settle(); smb().show(dock()); assertTrue(covers().isEmpty());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ViewGroup rows = a.findViewById(R.id.menu_buttons); assertEquals(6, rows.getChildCount()); assertEquals(View.GONE, rows.getChildAt(4).getVisibility()); assertEquals(View.VISIBLE, rows.getChildAt(3).getVisibility());
        rows.getChildAt(3).findViewById(R.id.cell_app).performClick(); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); ListView l = d.findViewById(R.id.picker_list); waitFor(() -> l.getCount() >= 3); assertFalse(list(l).contains("Климат")); ((EditText) d.findViewById(R.id.picker_search)).setText("radio"); assertEquals(1, l.getCount()); l.performItemClick(null, 0, 0); settle(); assertFalse(d.isShowing()); assertEquals("com.gwm.radio", Prefs.menuApp(Prefs.of(s), MenuButton.NAVIGATION)); assertEquals("Радио", ((TextView) rows.getChildAt(3).findViewById(R.id.button_app)).getText().toString());
        rows.getChildAt(3).findViewById(R.id.cell_app).performClick(); d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); d.getButton(DialogInterface.BUTTON_NEUTRAL).performClick(); settle(); assertNull(Prefs.menuApp(Prefs.of(s), MenuButton.NAVIGATION)); assertEquals("Заводское действие", ((TextView) rows.getChildAt(3).findViewById(R.id.button_app)).getText().toString());
    }
    static int alpha(View v) { v.measure(View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 120, 160); Bitmap b = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); return Color.alpha(b.getPixel(5, 5)); }
    @Test public void factoryIconCanStay() {
        apps(); start(); Prefs.of(s).edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").apply(); settle(); smb().show(dock()); View c = covers().get(MenuButton.NAVIGATION); assertNotNull(((ImageView) c).getDrawable()); assertEquals(255, alpha(c));
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ViewGroup rows = a.findViewById(R.id.menu_buttons); assertFalse(rows.getChildAt(1).findViewById(R.id.button_pick_icon).isEnabled()); View f = rows.getChildAt(3).findViewById(R.id.button_pick_icon); assertTrue(f.isEnabled());
        NavTest.icons(f).getChildAt(1).performClick(); settle(); smb().show(dock()); c = covers().get(MenuButton.NAVIGATION); assertNull(((ImageView) c).getDrawable()); assertEquals(0, alpha(c)); while (started() != null); c.performClick(); assertEquals("ru.maps", started()); assertEquals("Карты", c.getContentDescription());
        a.finish(); a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); rows = a.findViewById(R.id.menu_buttons); f = rows.getChildAt(3).findViewById(R.id.button_pick_icon); NavTest.icons(f).getChildAt(0).performClick(); settle(); smb().show(dock()); assertEquals(255, alpha(covers().get(MenuButton.NAVIGATION))); NavTest.icons(f).getChildAt(1).performClick();
        a.findViewById(R.id.menu_factory).performClick(); settle(); assertFalse(f.isEnabled()); assertFalse(Prefs.hasFactoryIcon(Prefs.of(s), MenuButton.NAVIGATION)); smb().show(dock()); assertTrue(covers().isEmpty());
    }
    static void seal(Object n) { try { Method m = android.view.accessibility.AccessibilityNodeInfo.class.getMethod("setSealed", boolean.class); m.invoke(n, true); } catch (Exception e) { throw new RuntimeException(e); } }
    /** The menu is found in the windows the system reports, by SystemUI's own view names. */
    @Implements(android.view.accessibility.AccessibilityNodeInfo.class) public static class Nodes extends ShadowAccessibilityNodeInfo { @Implementation protected void enforceSealed() {} @Implementation protected void enforceNotSealed() {}
        @Implementation protected List<android.view.accessibility.AccessibilityNodeInfo> findAccessibilityNodeInfosByViewId(String id) { return id.endsWith(":id/navi") ? Collections.singletonList(found) : Collections.emptyList(); } static android.view.accessibility.AccessibilityNodeInfo found; }
    @Test @Config(shadows = {Services.class, Nodes.class}) public void findsTheMenuOnScreen() {
        apps(); start(); Prefs.of(s).edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").apply();
        android.view.accessibility.AccessibilityNodeInfo root = android.view.accessibility.AccessibilityNodeInfo.obtain(new View(s)); root.setPackageName("com.android.systemui"); android.view.accessibility.AccessibilityNodeInfo n = android.view.accessibility.AccessibilityNodeInfo.obtain(new View(s)); n.setViewIdResourceName("com.android.systemui:id/navi"); n.setVisibleToUser(true); n.setBoundsInScreen(new Rect(0, 700, 120, 860)); Nodes.found = n;
        android.view.accessibility.AccessibilityWindowInfo w = android.view.accessibility.AccessibilityWindowInfo.obtain(); ShadowAccessibilityWindowInfo sw = Shadow(w); sw.setType(android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM); sw.setRoot(root); sw.setBoundsInScreen(new Rect(0, 0, 128, 1080)); ((ShadowAccessibilityService) Shadow(s)).setWindows(Collections.singletonList(w));
        s.onAccessibilityEvent(android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED)); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); assertEquals(1, covers().size()); assertEquals(700, ((WindowManager.LayoutParams) covers().get(MenuButton.NAVIGATION).getLayoutParams()).y);
        ((ShadowAccessibilityService) Shadow(s)).setWindows(Collections.emptyList()); s.onAccessibilityEvent(android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED)); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); assertTrue(covers().isEmpty());
    }
    @Test public void menuButtonWithoutThePermission() {
        start(); assertEquals(View.GONE, mb().getVisibility()); assertEquals(128 + lp().width / 6, x(lp())); mb().performClick(); settle(); assertNull(policy()); assertEquals("Меню не скрыть: нет системного права. Выдать его можно в настройках OneTap.", ShadowToast.getTextOfLatestToast());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); assertEquals("Включена", text(a, R.id.status_service)); assertEquals(View.GONE, a.findViewById(R.id.enable).getVisibility());
        for (int id : new int[] {R.id.lock_menu_button, R.id.lock_apps, R.id.badge_apps}) assertEquals(View.VISIBLE, a.findViewById(id).getVisibility()); assertEquals(0.35f, a.findViewById(R.id.card_apps).getAlpha(), 0.01); assertEquals(1f, a.findViewById(R.id.menu_buttons).getAlpha(), 0.01);
        a.findViewById(R.id.lock_menu_button).performClick(); assertTrue(ShadowAlertDialog.getLatestDialog().isShowing());
    }
    static boolean shownTab(android.app.Activity a, int name) { ViewGroup tabs = a.findViewById(R.id.tabs); for (int k = 0; k < tabs.getChildCount(); k++) if (a.getString(name).contentEquals(String.valueOf(tabs.getChildAt(k).getContentDescription()))) return tabs.getChildAt(k).getVisibility() == View.VISIBLE; throw new AssertionError(); }
    static void tab(android.app.Activity a, int i) { ((SideTabs) a.findViewById(R.id.tabs)).select(i); }
    static String text(android.app.Activity a, int id) { return ((TextView) a.findViewById(id)).getText().toString(); }
    static void allow() { shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.WRITE_SECURE_SETTINGS"); }
    void shade(boolean open) { ContentResolver r = s.getContentResolver(); Settings.System.putInt(r, "quicksettings_statusbar_open", open ? 0 : 1); r.notifyChange(Settings.System.getUriFor("quicksettings_statusbar_open"), null); settle(); }
    @Test public void hidesUnderTheShade() {
        Settings.System.putInt(RuntimeEnvironment.getApplication().getContentResolver(), "quicksettings_statusbar_open", 0);
        start(); assertEquals(View.VISIBLE, bar().getVisibility()); shade(true); assertEquals(View.GONE, bar().getVisibility()); shade(false); assertEquals(View.VISIBLE, bar().getVisibility());
        ModeBarService old = s; ctl.destroy(); ctl = null; Settings.System.putInt(old.getContentResolver(), "quicksettings_statusbar_open", 0); old.getContentResolver().notifyChange(Settings.System.getUriFor("quicksettings_statusbar_open"), null); shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void enablingKeepsOtherServices() {
        Context c = RuntimeEnvironment.getApplication(); ContentResolver r = c.getContentResolver(); String dm = "com.haval.akppmodes/com.haval.akppmodes.service.KeyAccessibilityService", me = "com.haval.modebar/com.haval.modebar.ModeBarService";
        Settings.Secure.putString(r, "enabled_accessibility_services", dm); BootReceiver b = new BootReceiver(); Intent i = new Intent(Intent.ACTION_BOOT_COMPLETED);
        b.onReceive(c, i); assertEquals(dm, Settings.Secure.getString(r, "enabled_accessibility_services"));
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.WRITE_SECURE_SETTINGS");
        b.onReceive(c, i); b.onReceive(c, i); assertEquals(dm + ":" + me, Settings.Secure.getString(r, "enabled_accessibility_services")); assertEquals(1, Settings.Secure.getInt(r, "accessibility_enabled", 0));
        ServiceSwitch.restart(c); assertEquals(dm, Settings.Secure.getString(r, "enabled_accessibility_services")); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)); assertEquals(dm + ":" + me, Settings.Secure.getString(r, "enabled_accessibility_services"));
    }
    static void png(View v, int w, int h, int bg, String name) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); if (bg != 0) c.drawColor(bg); v.draw(c); try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/" + name)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    @Test public void settingsScreen() throws Exception {
        MainActivity off = Robolectric.buildActivity(MainActivity.class).setup().get(); assertEquals("Не запущена", text(off, R.id.status_service)); View on = off.findViewById(R.id.enable); assertEquals(View.VISIBLE, on.getVisibility());
        ShadowActivity so = org.robolectric.shadow.api.Shadow.extract(off); on.performClick(); Intent go = so.getNextStartedActivity(); assertEquals("android.settings.ACCESSIBILITY_SETTINGS", go.getAction()); assertEquals("com.android.settings", go.getPackage());
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true); on.performClick(); assertNull(so.getNextStartedActivity()); assertEquals("Список служб не открылся. Включите OneTap в специальных возможностях ГУ.", ShadowToast.getTextOfLatestToast()); shadowOf(RuntimeEnvironment.getApplication()).checkActivities(false); off.finish();
        car.cache.remove(DM); start(); MainActivity n = Robolectric.buildActivity(MainActivity.class).setup().get(); n.finish();
        car.push(DM, "1"); settle();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); assertEquals(View.GONE, a.findViewById(R.id.enable).getVisibility());
        View row = a.findViewById(R.id.slider_position); int x = x(lp()); row.findViewById(R.id.slider_more).performClick(); settle(); assertTrue(x(lp()) > x); assertEquals("one button and a step", lp().width / 6 + 10, Prefs.number(Prefs.of(a), Prefs.INDENT));
        ((Switch) a.findViewById(R.id.switch_visible)).performClick(); settle(); assertEquals(View.GONE, bar().getVisibility()); ((Switch) a.findViewById(R.id.switch_visible)).performClick(); settle(); assertEquals(View.VISIBLE, bar().getVisibility());
        a.findViewById(R.id.reset).performClick(); settle(); assertEquals(x, x(lp()));
    }
}
