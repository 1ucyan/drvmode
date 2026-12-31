package com.haval.modebar;
import static org.junit.Assert.*;
import android.accessibilityservice.AccessibilityService; import android.content.*; import android.content.pm.*; import android.os.*; import android.view.*;
import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** 2.22: the way home out of Android Auto and out of CarPlay, which is a window above all apps. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class HomeTest {
    FloatTest f = new FloatTest(); ModeBarTest t = f.t; CarHome home;
    /** The state CarPlay answers with: 0 has the screen, 1 has not. */
    int screen = 1; int asked;
    @Before public void up() throws Exception { f.up(); t.start(); home = (CarHome) ModeBarTest.get(t.s, "carHome"); launcher(); DiagLog.clear(); }
    @After public void down() { f.down(); }
    static android.app.Application app() { return RuntimeEnvironment.getApplication(); }
    static void launcher() { launcher("com.gwm.app.launcher"); }
    static ResolveInfo home(String name) { ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.packageName = name; r.activityInfo.name = "Home"; r.activityInfo.applicationInfo = new ApplicationInfo(); r.activityInfo.applicationInfo.packageName = name; r.isDefault = true; return r; }
    static void launcher(String name) { Shadows.shadowOf(app().getPackageManager()).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(name), home(name)); }
    static void choice(String type) { android.provider.Settings.Secure.putString(app().getContentResolver(), "LAUNCHER_TYPE", type); }
    String opened() { assertTrue(Apps.openCarHome(t.s)); return next().getPackage().substring(8); }
    @Test public void theHomeScreenInUse() throws Exception {
        assertEquals("a firmware with the old one alone", "app.launcher", opened()); launcher("com.gwm.dynamiclauncher"); assertEquals("the newer one", "dynamiclauncher", opened()); choice("0"); assertEquals("dynamiclauncher", opened()); choice("1"); assertEquals("dynamiclauncher", opened()); choice("2"); assertEquals("chosen by the user", "app.launcher", opened()); assertTrue(log(), log().contains("выбор в машине 2"));
        choice(null); Shadows.shadowOf(app().getPackageManager()).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), home("com.gwm.app.launcher")); assertEquals("the system's word when the car has none", "app.launcher", opened()); choice("0"); assertEquals("the car's word first", "dynamiclauncher", opened());
    }
    void carPlay() { Binder b = new Binder() { @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) { assertEquals("only a question", 23, code); in.enforceInterface("com.gdc.carplay.sdk.ICarPlayServiceBinder"); asked++; out.writeNoException(); out.writeInt(1); out.writeInt(screen); return true; } };
        Shadows.shadowOf(app()).setComponentNameAndServiceForBindServiceForIntent(new Intent("gdc.intent.action.GDC_SERVICE_BIND").setPackage(CarHome.CARPLAY), new ComponentName(CarHome.CARPLAY, "CpService"), b); }
    void front(String app) throws Exception { ((SideMenu) ModeBarTest.get(t.s, "menu")).onForeground(app); }
    Intent next() { return Shadows.shadowOf(app()).getNextStartedActivity(); }
    View veil() { return (View) ModeBarTest.get(home, "veil"); }
    String log() { return String.join("\n", DiagLog.lines()); }
    void go() { home.go(); f.w.wait(100); }

    @Test public void outOfAnApp() throws Exception {
        carPlay(); front(CarHome.ANDROID_AUTO); go(); Intent i = next(); assertEquals("com.gwm.app.launcher", i.getPackage()); assertTrue(i.hasCategory(Intent.CATEGORY_HOME)); assertNull("CarPlay has not the screen", veil()); front("com.gwm.app.launcher"); f.w.wait(1000); assertTrue("no need for the system's home", f.actions().isEmpty()); assertTrue(log(), log().contains("впереди com.gwm.app.aap, CarPlay не на экране") && log().contains("теперь впереди com.gwm.app.launcher"));
        front(CarHome.ANDROID_AUTO); go(); assertNotNull(next()); f.w.wait(1000); assertEquals("it stayed in front", Arrays.asList("2"), f.actions()); assertTrue(log(), log().contains("нажимаю «Домой» системы")); assertNull(next());
    }
    @Test public void outOfCarPlay() throws Exception {
        carPlay(); screen = 0; front("com.gwm.app.launcher"); go(); assertNotNull(veil()); WindowManager.LayoutParams p = (WindowManager.LayoutParams) veil().getLayoutParams(); assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, p.type); assertEquals("takes the focus", 0, p.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE); assertNull("not before CarPlay has seen the veil", next());
        go(); f.w.wait(400); Intent i = next(); assertEquals("first an activity of ours: the home screen is there already", HomeActivity.class.getName(), i.getComponent().getClassName()); assertNull("one tap is enough", next()); f.w.wait(900); assertNotNull("until CarPlay has left", veil()); screen = 1; f.w.wait(300); assertNull(veil()); f.w.wait(1000); assertTrue(log(), log().contains("CarPlay отдал экран")); assertTrue(f.actions().isEmpty());
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get(); assertNull(next()); f.w.wait(300); assertEquals("com.gwm.app.launcher", next().getPackage()); assertTrue(a.isFinishing());
        go(); assertNotNull("ready for the next time", next());
    }
    @Test public void carPlayDoesNotLeave() throws Exception { carPlay(); screen = 0; go(); f.w.wait(4200); assertNull("the screen is not left dark", veil()); assertTrue(log(), log().contains("не отдал экран")); f.w.wait(1000); assertEquals(false, ModeBarTest.get(home, "busy")); screen = 0; go(); assertNotNull(veil()); t.s.onDestroy(); assertNull("nor when the service ends", ModeBarTest.get(home, "veil")); ModeBarTest.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5)); }
    @Test public void noCarPlayAtAll() throws Exception { Shadows.shadowOf(app()).declareActionUnbindable("gdc.intent.action.GDC_SERVICE_BIND"); go(); assertEquals("com.gwm.app.launcher", next().getPackage()); assertNull(veil()); assertEquals(0, asked); }
}
