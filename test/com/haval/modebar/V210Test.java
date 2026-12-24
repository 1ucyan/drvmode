package com.haval.modebar;
import static org.junit.Assert.*;
import android.Manifest; import android.app.*; import android.content.*; import android.content.pm.*; import android.view.*; import android.widget.*;
import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.10 adds: the user's icons, the head unit's own rule for the seat, the window that asks for the storage. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V210Test {
    static final String RIGHT = Manifest.permission.WRITE_EXTERNAL_STORAGE, GRANT = "pm grant com.haval.modebar " + RIGHT, PATH = "HUT related information → включить Network ADB mode port switch";
    V27Test v = new V27Test(); ModeBarTest t = v.t;
    @Before public void up() { v.up(); SettingsFile.file().delete(); }
    @After public void down() { v.down(); Updater.replace(null); SettingsFile.file().delete(); }
    static Application app() { return RuntimeEnvironment.getApplication(); }
    static SharedPreferences p() { return Prefs.of(app()); }
    static MainActivity open() { return Robolectric.buildActivity(MainActivity.class).setup().visible().get(); }
    static AlertDialog last() { return (AlertDialog) ShadowAlertDialog.getLatestDialog(); }
    static void idle() { ModeBarTest.shadowOf(android.os.Looper.getMainLooper()).idle(); }
    static String text(AlertDialog d, int id) { return ((TextView) d.findViewById(id)).getText().toString(); }
    static int resource(ImageView i) { return Shadows.shadowOf(i.getDrawable()).getCreatedFromResId(); }
    int alpha() { return ((ImageView) V27Test.seats(t).getChildAt(0)).getImageAlpha(); }
    List<String> tap(String gear, String speed) { t.car.cache.put(V27Test.GEAR, gear); if (speed == null) t.car.cache.remove(V27Test.SPEED); else t.car.cache.put(V27Test.SPEED, speed); V27Test.seats(t).getChildAt(1).performClick(); v.settle(); return v.sets(); }

    @Test public void headUnitsRuleOnlyWhenChosen() throws Exception {
        assertTrue("on by default", Prefs.flag(p(), Prefs.SEAT_ONLY_PARKED)); t.start(); assertTrue(tap("4", "0.0").isEmpty()); assertTrue(tap("3", "5").isEmpty());
        MainActivity a = open(); ModeBarTest.tab(a, 1); Switch s = a.findViewById(R.id.seat_only_parked); assertTrue(s.isChecked()); s.performClick(); t.settle(); assertFalse(Prefs.flag(p(), Prefs.SEAT_ONLY_PARKED));
        List<String> sent = Collections.singletonList(V27Test.SEAT + "=5"); for (String[] ok : new String[][] {{"3", "0.0"}, {"4", "0"}, {"1", "6.9"}, {"-1", "0.0"}}) assertEquals(ok[0] + " " + ok[1], sent, tap(ok[0], ok[1]));
        for (String no : new String[] {"7", "7.0", "60", "-1", "", "x", "NaN", "Infinity", null}) { ShadowToast.reset(); assertTrue("speed " + no, tap("3", no).isEmpty()); assertEquals("По правилам ГУ кресло двигается на скорости ниже 7 км/ч", V27Test.toast()); }
        t.car.push(V27Test.GEAR, "4"); v.settle(); assertEquals("bright in any gear", 255, alpha()); ModeBarTest.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); assertEquals("Кнопки работают по правилам ГУ: на скорости ниже 7 км/ч", ModeBarTest.text(a.findViewById(R.id.page_seats), R.id.seat_state));
        s.performClick(); t.settle(); assertEquals("dimmed at once", 115, alpha()); t.car.cache.put(V27Test.SPEED, "0.0"); assertTrue(tap("4", "0.0").isEmpty()); assertEquals("Кресло двигается только в P на стоящей машине", V27Test.toast()); assertEquals(sent, tap("3", "0.0"));
        s.performClick(); t.settle(); t.car.death.binderDied(); v.settle(); assertEquals("no link", 115, alpha()); SettingsFile.resetAll(app(), p()); assertTrue("back after a reset", Prefs.flag(p(), Prefs.SEAT_ONLY_PARKED));
    }
    @Test public void usersSeatIcons() throws Exception {
        t.start(); MainActivity a = open(); ModeBarTest.tab(a, 1); LinearLayout like = a.findViewById(R.id.seat_packs), own = a.findViewById(R.id.seat_packs_own); assertEquals(5, like.getChildCount()); assertEquals(3, own.getChildCount()); assertTrue(like.getChildAt(1).isSelected());
        String[] names = {"Кресло", "Плотное кресло", "Номер в круге"}, numbers = {"s01", "s02", "s05"}; p().edit().putBoolean("seat_visible", true).apply();
        for (int i = 0; i < 3; i++) { assertEquals(names[i], ModeBarTest.text(own.getChildAt(i), R.id.pack_name)); own.getChildAt(i).performClick(); t.settle(); assertEquals(numbers[i], p().getString("seat_icon_pack", null)); assertFalse("one chosen over both rows", like.getChildAt(1).isSelected()); for (int k = 0; k < 3; k++) assertEquals(k == i, own.getChildAt(k).isSelected()); for (int n = 0; n < 3; n++) assertEquals("ic_seat_" + numbers[i] + "_" + (n + 1), app().getResources().getResourceEntryName(resource((ImageView) V27Test.seats(t).getChildAt(n)))); }
        MainActivity again = open(); assertTrue(((LinearLayout) again.findViewById(R.id.seat_packs_own)).getChildAt(2).isSelected()); like.getChildAt(0).performClick(); assertFalse(own.getChildAt(2).isSelected()); assertEquals("01", p().getString("seat_icon_pack", null)); assertEquals("a mode pack has no such number", IconPack.SILHOUETTE, IconPack.byNumber("s01"));
    }
    @Test public void updateSignInItsOwnColours() throws Exception {
        t.start(); V29Test.release(); t.settle(); ImageView i = (ImageView) ((LinearLayout) ModeBarTest.get(ModeBarTest.get(t.s, "updateButton"), "row")).getChildAt(0); assertEquals(R.drawable.ic_update, resource(i)); assertNull("the dot keeps its colour", i.getImageTintList());
        p().edit().putBoolean("dark_icons", true).apply(); t.settle(); assertEquals(R.drawable.ic_update_mono, resource(i)); assertEquals(android.graphics.Color.BLACK, i.getImageTintList().getDefaultColor()); p().edit().putBoolean("dark_icons", false).apply(); t.settle(); assertEquals(R.drawable.ic_update, resource(i)); assertNull(i.getImageTintList());
    }
    @Test public void storageAskedOnSavingAndGiven() throws Exception {
        ModeBarTest.shadowOf(app()).denyPermissions(RIGHT); MainActivity a = open(); assertNull("not before it is needed", last()); a.findViewById(R.id.settings_export).performClick(); AlertDialog d = last(); assertTrue(d.isShowing()); assertFalse(SettingsFile.file().exists()); assertTrue(text(d, R.id.permission_why).contains("Загрузки"));
        d.getButton(-1).performClick(); assertTrue("waits for the answer", d.isShowing()); assertTrue(Arrays.asList(Shadows.shadowOf(a).getLastRequestedPermission().requestedPermissions).contains(RIGHT)); ModeBarTest.shadowOf(app()).grantPermissions(RIGHT); a.onRequestPermissionsResult(7, new String[] {RIGHT}, new int[] {0}); idle(); assertFalse(d.isShowing()); assertTrue("saved by itself", SettingsFile.file().exists());
        a.findViewById(R.id.settings_import).performClick(); assertSame("not asked again", d, last()); assertTrue(AppTab.diagnosticsText(a).contains("Право на запись в «Загрузки»: есть"));
        PackageInfo i = app().getPackageManager().getPackageInfo("com.haval.modebar", PackageManager.GET_PERMISSIONS); assertTrue("for AcAdbManager", Arrays.asList(i.requestedPermissions).contains(RIGHT));
    }
    @Test public void storageThroughAdbWithoutThePrompt() throws Exception {
        ModeBarTest.shadowOf(app()).denyPermissions(RIGHT); MainActivity a = open();
        try (FakeAdbd f = new FakeAdbd(FakeAdbd.Mode.OPEN)) {
            f.onCommand = () -> ModeBarTest.shadowOf(app()).grantPermissions(RIGHT); ShadowSystemProperties.override("service.adb.tcp.port", "" + f.port());
            a.findViewById(R.id.settings_export).performClick(); AlertDialog d = last(); d.getButton(-1).performClick(); a.onRequestPermissionsResult(7, new String[] {RIGHT}, new int[] {-1}); assertTrue(d.isShowing()); assertEquals("Дать через отладку", d.getButton(-1).getText().toString()); assertTrue("nothing without a second tap", f.commands.isEmpty()); assertTrue(text(d, R.id.permission_progress).startsWith("Права пока нет"));
            d.getButton(-1).performClick(); ModeBarTest.waitFor(() -> !d.isShowing()); f.join(5000); if (f.error != null) throw new AssertionError(f.error); assertEquals(Collections.singletonList(GRANT), f.commands); assertTrue(SettingsFile.file().exists());
        }
    }
    @Test public void storageCancelled() { ModeBarTest.shadowOf(app()).denyPermissions(RIGHT); MainActivity a = open(); a.findViewById(R.id.settings_export).performClick(); AlertDialog d = last(); d.getButton(-1).performClick(); d.getButton(-2).performClick(); idle(); a.onRequestPermissionsResult(7, new String[0], new int[0]); assertFalse(d.isShowing()); assertFalse(SettingsFile.file().exists()); a.onRequestPermissionsResult(8, new String[0], new int[0]); a.findViewById(R.id.settings_import).performClick(); assertNotSame("asked again next time", d, last()); }
    @Test public void fullPathInTheEngineeringMenu() {
        MainActivity a = open(); ModeBarTest.tab(a, 3); a.findViewById(R.id.lock_menu_button).performClick(); AlertDialog d = last(); ArrayList<View> found = new ArrayList<>(); d.getWindow().getDecorView().findViewsWithText(found, "Инженерное меню → " + PATH, View.FIND_VIEWS_WITH_TEXT); assertEquals(1, found.size());
        d.getButton(-3).performClick(); assertTrue(text(d, R.id.permission_progress).contains(PATH)); assertTrue(a.getString(R.string.permission_no_adb).contains(PATH));
    }
}
