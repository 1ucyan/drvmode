package com.haval.modebar;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
import android.app.AlertDialog; import android.view.*; import android.widget.*; import java.io.*; import java.nio.file.*; import java.security.*; import java.security.interfaces.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PermissionTest {
    static final String GRANT = "pm grant com.haval.modebar android.permission.WRITE_SECURE_SETTINGS";
    @Before public void up() { RuntimeEnvironment.getApplication().getSharedPreferences("first", 0).edit().putBoolean("service_asked", true).commit(); ModeBarTest.Services.adapter = new FakeAdapter(); }
    MainActivity open() { return Robolectric.buildActivity(MainActivity.class).setup().visible().get(); }
    static String said(AlertDialog d) { TextView v = d.findViewById(R.id.permission_progress); return v.getVisibility() == View.VISIBLE ? v.getText().toString() : ""; }
    static void shot(AlertDialog d, String n) throws Exception { shadowOf(android.os.Looper.getMainLooper()).idle(); View v = d.getWindow().getDecorView(); ModeBarTest.png(v, v.getWidth(), v.getHeight(), 0xFF303840, n); System.out.println(n + " " + v.getWidth() + "x" + v.getHeight()); }
    static TextView titleOf(AlertDialog d) { java.util.ArrayList<View> found = new java.util.ArrayList<>(); d.getWindow().getDecorView().findViewsWithText(found, "DrvMode F7 нужно системное право", View.FIND_VIEWS_WITH_TEXT); assertEquals(1, found.size()); return (TextView) found.get(0); }
    @Test public void keyLooksLikeTheRealOne() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        for (int i = 0; i < 3; i++) { KeyPair k = g.generateKeyPair(); String e = LocalAdb.encode((RSAPublicKey) k.getPublic()); FakeAdbd.parse(e); Files.write(Paths.get("tmp/key" + i), ("-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64, new byte[] {10}).encodeToString(k.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n").getBytes()); Files.write(Paths.get("tmp/key" + i + ".ours"), e.split(" ")[0].getBytes()); }
    }
    @Test public void talksToEveryKindOfDaemon() throws Exception {
        for (FakeAdbd.Mode m : new FakeAdbd.Mode[] {FakeAdbd.Mode.OPEN, FakeAdbd.Mode.ASKS, FakeAdbd.Mode.ASKS_THEN_SIGNATURE}) try (FakeAdbd f = new FakeAdbd(m); LocalAdb a = new LocalAdb()) {
            f.output = "привет\n"; int[] asked = {0}; a.connect(f.port(), () -> asked[0]++); assertEquals("привет", a.shell("id")); a.close(); f.join(5000); if (f.error != null) throw new AssertionError(m.name(), f.error); assertTrue(f.ended); assertEquals(m == FakeAdbd.Mode.OPEN ? 0 : 1, asked[0]); assertEquals(Collections.singletonList("id"), f.commands);
        }
    }
    @Test public void askedOnlyFromTheMenuTabAndGranted() throws Exception {
        try (FakeAdbd f = new FakeAdbd(FakeAdbd.Mode.ASKS)) {
            f.onCommand = ModeBarTest::allow; ShadowSystemProperties.override("service.adb.tcp.port", "" + f.port());
            MainActivity a = open(); assertNull("no window at start", ShadowAlertDialog.getLatestDialog()); assertFalse(Prefs.flag(Prefs.of(a), Prefs.MENU_BUTTON)); Switch sw = a.findViewById(R.id.switch_menu); assertFalse(sw.isChecked());
            ModeBarTest.tab(a, 3); a.findViewById(R.id.lock_menu_button).performClick(); AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog(); assertTrue(d.isShowing()); assertEquals(android.graphics.Color.WHITE, titleOf(d).getCurrentTextColor()); assertEquals("", said(d)); assertEquals("Дать право", d.getButton(-1).getText().toString()); assertEquals("Отменить", d.getButton(-2).getText().toString()); shot(d, "permission.png");
            assertEquals(View.VISIBLE, a.findViewById(R.id.lock_apps).getVisibility()); assertTrue(f.commands.isEmpty()); d.getButton(-1).performClick(); assertFalse(d.getButton(-1).isEnabled()); ModeBarTest.waitFor(() -> !d.isShowing());
            f.join(5000); if (f.error != null) throw new AssertionError(f.error); assertTrue(f.ended); assertEquals(Collections.singletonList(GRANT), f.commands); assertEquals("Право выдано", ShadowToast.getTextOfLatestToast());
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); assertTrue(android.provider.Settings.Secure.getString(a.getContentResolver(), "enabled_accessibility_services").contains("ModeBarService")); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); assertEquals(View.GONE, a.findViewById(R.id.lock_apps).getVisibility()); assertEquals(View.GONE, a.findViewById(R.id.lock_menu_button).getVisibility()); assertEquals(1f, a.findViewById(R.id.card_apps).getAlpha(), 0.01); assertTrue(sw.isChecked()); assertTrue(Prefs.flag(Prefs.of(a), Prefs.MENU_BUTTON));
        }
    }
    @Test public void cancelledThenFromSettings() throws Exception {
        MainActivity a = open(); a.findViewById(R.id.lock_apps).performClick(); AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog(); d.getButton(-2).performClick(); shadowOf(android.os.Looper.getMainLooper()).idle(); assertFalse(d.isShowing()); a.finish(); a = open(); assertSame("no window by itself", d, ShadowAlertDialog.getLatestDialog()); assertEquals(View.VISIBLE, a.findViewById(R.id.lock_apps).getVisibility());
        try (FakeAdbd f = new FakeAdbd(FakeAdbd.Mode.DENIES)) {
            ShadowSystemProperties.override("service.adb.tcp.port", "" + f.port()); a.findViewById(R.id.lock_apps).performClick(); AlertDialog e = (AlertDialog) ShadowAlertDialog.getLatestDialog(); assertTrue(e.isShowing()); e.getButton(-1).performClick(); ModeBarTest.waitFor(() -> said(e).contains("запрос отклонён")); assertTrue(said(e), said(e).contains("\n" + GRANT)); assertTrue(e.getButton(-1).isEnabled()); assertEquals("Повторить", e.getButton(-1).getText().toString()); shot(e, "permission_denied.png"); if (f.error != null) throw new AssertionError(f.error);
        }
        AlertDialog e = (AlertDialog) ShadowAlertDialog.getLatestDialog(); e.getButton(-1).performClick(); ModeBarTest.waitFor(() -> said(e).contains("Не удалось подключиться")); assertTrue(e.getButton(-1).isEnabled());
        try (FakeAdbd f = new FakeAdbd(FakeAdbd.Mode.OPEN)) { f.output = "Security exception: no"; ShadowSystemProperties.override("service.adb.tcp.port", "" + f.port()); e.getButton(-1).performClick(); ModeBarTest.waitFor(() -> said(e).contains("право не выдало. Security exception: no")); }
        try (FakeAdbd f = new FakeAdbd(FakeAdbd.Mode.SILENT)) { ShadowSystemProperties.override("service.adb.tcp.port", "" + f.port()); e.getButton(-1).performClick(); ModeBarTest.waitFor(() -> said(e).contains("ГУ спрашивает")); e.getButton(-2).performClick(); shadowOf(android.os.Looper.getMainLooper()).idle(); f.join(5000); assertTrue("cancel closes the connection", f.ended); }
    }
    @Test public void noWindowWithThePermission() { ModeBarTest.allow(); MainActivity a = open(); assertNull(ShadowAlertDialog.getLatestDialog()); assertEquals(View.GONE, a.findViewById(R.id.lock_apps).getVisibility()); assertEquals(View.GONE, a.findViewById(R.id.badge_menu_button).getVisibility()); }
}
