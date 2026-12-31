package com.haval.modebar;
import static org.junit.Assert.*;
import android.app.*; import android.content.*; import android.content.pm.*; import android.os.*; import android.provider.Settings; import android.view.*; import android.widget.*;
import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.9 adds: the settings of Android, the sign of an update, the engineering menu, the question at the first start. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V29Test {
    static final String NEW = "{\"versionCode\":99,\"versionName\":\"9.9\",\"file\":\"a.apk\",\"size\":1,\"sha256\":\"\",\"notes\":[\"x\"]}";
    static final ComponentName MAIN = new ComponentName("com.android.settings", "com.android.settings.Settings");
    ModeBarTest t = new ModeBarTest();
    @Before public void up() { t.up(); }
    @After public void down() { t.down(); Updater.replace(null); }
    static android.app.Application app() { return RuntimeEnvironment.getApplication(); }
    static SharedPreferences p() { return Prefs.of(app()); }
    static Intent next() { return ModeBarTest.shadowOf(app()).getNextStartedActivity(); }
    static void screen(ComponentName c, boolean exported, String... categories) throws Exception {
        ShadowPackageManager pm = ModeBarTest.Shadow(app().getPackageManager()); ModeBarTest.install(c.getPackageName(), "Settings", true, false); ActivityInfo i = pm.addActivityIfNotPresent(c); i.exported = exported; pm.addOrUpdateActivity(i);
        IntentFilter f = new IntentFilter(Intent.ACTION_MAIN); for (String x : categories) f.addCategory(x); pm.addIntentFilterForActivity(c, f);
    }
    static MainActivity open() { return Robolectric.buildActivity(MainActivity.class).setup().get(); }
    static void firstStart() { app().getSharedPreferences("first", 0).edit().clear().commit(); }
    static AlertDialog last() { return (AlertDialog) ShadowAlertDialog.getLatestDialog(); }
    LinearLayout sign() { return (LinearLayout) ModeBarTest.get(ModeBarTest.get(t.s, "updateButton"), "row"); }
    WindowManager.LayoutParams at() { return (WindowManager.LayoutParams) ModeBarTest.get(ModeBarTest.get(t.s, "updateButton"), "params"); }
    static void release() { app().getSharedPreferences("update", 0).edit().putString("found", NEW).commit(); Updater.replace(new Updater(app(), "http://127.0.0.1:1/")); }

    @Test public void androidSettingsLikeTheUsersApk() throws Exception {
        screen(MAIN, true); Apps.launch(app(), "com.android.settings"); Intent i = next(); assertEquals(MAIN, i.getComponent()); assertEquals(Intent.ACTION_MAIN, i.getAction()); assertEquals("the same flags", 335544320, i.getFlags());
        ModeBarTest.apps(); List<Apps.App> l = Apps.load(app(), true); assertEquals("Настройки Android", l.get(0).label); assertEquals(1, l.stream().filter(a -> a.packageName.equals("com.android.settings")).count()); assertEquals("Настройки Android", Apps.label(app(), "com.android.settings"));
        assertFalse("not in the list of apps that hide the menu under our name", Apps.load(app(), false).get(0).label.equals("Настройки Android"));
        MainActivity a = open(); a.findViewById(R.id.android_settings_open).performClick(); assertEquals(MAIN, ModeBarTest.shadowOf(app()).getNextStartedActivity().getComponent());
    }
    @Test public void onceInTheListEvenWithALauncherIcon() throws Exception { screen(MAIN, true, Intent.CATEGORY_LAUNCHER); List<Apps.App> l = Apps.load(app(), true); assertEquals("com.android.settings", l.get(0).packageName); assertEquals(1, l.stream().filter(a -> a.packageName.equals("com.android.settings")).count()); }
    @Test public void withoutThemNothingIsOffered() { ModeBarTest.apps(); for (Apps.App a : Apps.load(app(), true)) assertNotEquals("com.android.settings", a.packageName); }
    @Test public void androidSettingsFromTheWheel() throws Exception {
        screen(MAIN, true); p().edit().putString(WheelButton.LIM.hold, "ANDROID_SETTINGS").apply(); t.start(); t.car.push("sys.other.keyevent_notify", "[4002,0]"); t.settle(); ModeBarTest.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1100)); t.settle(); assertEquals(MAIN, next().getComponent());
    }
    @Test public void signOfAnUpdate() throws Exception {
        t.start(); assertEquals("no news, no sign", View.GONE, sign().getVisibility()); int one = t.lp().width / 6;
        int modes = ModeBarTest.x(t.lp()); release(); p().edit().putInt("seat_indent", 1000).apply(); t.settle(); assertEquals(View.VISIBLE, sign().getVisibility()); assertEquals("next to the side menu", 128, ModeBarTest.x(at())); assertEquals(one, at().width); assertEquals(t.lp().height, at().height); assertEquals("nothing moves for it", modes, ModeBarTest.x(t.lp()));
        p().edit().putInt("indent", 10).apply(); t.settle(); assertEquals(128, ModeBarTest.x(at())); assertEquals("not over it", 128 + one, ModeBarTest.x(t.lp())); p().edit().putInt("indent", 300).apply(); t.settle(); assertEquals(128, ModeBarTest.x(at())); assertEquals(128 + 300, ModeBarTest.x(t.lp()));
        p().edit().remove("indent").remove("seat_indent").putBoolean("seat_visible", true).putBoolean("seat_dark_icons", true).apply(); t.settle(); assertEquals("the seat is the first", 128 + one, ModeBarTest.x(V27Test.seatParams(t))); assertEquals(128, ModeBarTest.x(at())); assertEquals("looks like its neighbour", android.graphics.Color.BLACK, ((ImageView) sign().getChildAt(0)).getImageTintList().getDefaultColor());
        p().edit().remove("seat_dark_icons").putBoolean("seat_visible", false).putBoolean("visible", false).apply(); t.settle(); assertEquals("alone", 128, ModeBarTest.x(at())); assertEquals(View.VISIBLE, sign().getVisibility());
        t.car.push(ModeBarTest.CAM, "1"); t.settle(); assertEquals("not over the camera", View.GONE, sign().getVisibility()); t.car.push(ModeBarTest.CAM, "0"); t.settle(); assertEquals(View.VISIBLE, sign().getVisibility());
        sign().getChildAt(0).performClick(); Intent i = next(); assertEquals(MainActivity.class.getName(), i.getComponent().getClassName()); MainActivity a = Robolectric.buildActivity(MainActivity.class, i).setup().get(); assertEquals(View.VISIBLE, a.findViewById(R.id.page_app).getVisibility());
        ModeBarTest.tab(a, 0); a.onNewIntent(new Intent()); assertEquals(View.GONE, a.findViewById(R.id.page_app).getVisibility()); a.onNewIntent(i); assertEquals(View.VISIBLE, a.findViewById(R.id.page_app).getVisibility());
    }
    @Test public void signComesByItselfAfterALook() throws Exception {
        com.sun.net.httpserver.HttpServer web = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0); byte[] b = NEW.getBytes("UTF-8"); web.createContext("/", x -> { x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); }); web.start();
        try { Updater.replace(new Updater(app(), "http://127.0.0.1:" + web.getAddress().getPort() + "/")); t.start(); Updater.of(app()).look(); ModeBarTest.waitFor(() -> sign().getVisibility() == View.VISIBLE); } finally { web.stop(0); }
    }
    @Test public void askedForTheServiceOnce() {
        firstStart(); MainActivity a = open(); AlertDialog d = last(); assertTrue(d.isShowing()); d.getButton(-1).performClick(); ModeBarTest.shadowOf(Looper.getMainLooper()).idle(); Intent i = next(); assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, i.getAction()); assertEquals("com.android.settings", i.getPackage()); assertEquals("com.haval.modebar/com.haval.modebar.ModeBarService", i.getStringExtra(":settings:fragment_args_key"));
        open(); assertSame("only at the first start", d, last());
    }
    @Test public void notAskedWhenItIsOnOrMayBeSwitchedOnByTheApp() {
        firstStart(); Settings.Secure.putString(app().getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "a/b:com.haval.modebar/.ModeBarService"); open(); assertNull(last());
        Settings.Secure.putString(app().getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "a/b"); ModeBarTest.allow(); open(); assertNull(last()); t.start(); open(); assertNull(last());
    }
    @Test public void engineeringMenu() throws Exception {
        assertEquals("не установлено", EngineerMenu.describe(app())); MainActivity a = open(); ModeBarTest.tab(a, 7); a.findViewById(R.id.lock_menu_button).performClick(); AlertDialog d = last(); Button b = d.getButton(AlertDialog.BUTTON_NEUTRAL); assertEquals("Инженерное меню", b.getText().toString());
        b.performClick(); assertNull(next()); assertTrue(((TextView) d.findViewById(R.id.permission_progress)).getText().toString().startsWith("Инженерное меню не открылось"));
        ComponentName closed = new ComponentName(EngineerMenu.PACKAGE, "x.Closed"), main = new ComponentName(EngineerMenu.PACKAGE, "x.Main"); screen(closed, false); assertFalse(EngineerMenu.open(app())); screen(main, true); b.performClick(); assertEquals(main, next().getComponent()); assertTrue("the window waits", d.isShowing());
        String s = AppTab.diagnosticsText(a); assertTrue(s, s.contains("главный экран x.Main; открытые экраны: x.Main")); assertTrue(s, s.contains("Отладка (adb): выключена, порт сейчас 0"));
    }
}
