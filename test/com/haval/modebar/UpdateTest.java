package com.haval.modebar;
import static org.junit.Assert.*;
import android.app.AlertDialog; import android.app.Application; import android.content.*; import android.content.pm.PackageInfo; import android.view.*; import android.widget.*;
import com.sun.net.httpserver.HttpServer;
import java.io.*; import java.net.InetSocketAddress; import java.nio.charset.StandardCharsets; import java.security.MessageDigest; import java.util.*; import java.util.concurrent.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** Updates against a small web server on this machine: the look, the download, what is refused, the screen. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class UpdateTest {
    static final byte[] APK = new byte[300000];
    static { new Random(1).nextBytes(APK); }
    final Map<String, byte[]> files = new ConcurrentHashMap<>(); final List<String> asked = new CopyOnWriteArrayList<>(); HttpServer web; Updater u; Application app;

    @Before public void up() throws Exception {
        app = RuntimeEnvironment.getApplication(); DiagLog.init(app);  app.getSharedPreferences("first", 0).edit().putBoolean("service_asked", true).commit();
        web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        web.createContext("/", x -> { String n = x.getRequestURI().getPath().substring(3); asked.add(n + " " + x.getRequestHeaders().getFirst("User-Agent")); byte[] b = files.get(n);
            if (b == null) { x.getResponseHeaders().add("Location", "/d/latest.json"); x.sendResponseHeaders(302, -1); } else { x.sendResponseHeaders(200, b.length); try (OutputStream o = x.getResponseBody()) { o.write(b); } catch (IOException e) { /* the app hung up */ } } x.close(); });
        web.start(); site(99, "9.9", APK); archive("com.haval.modebar", 99); u = fresh();
    }
    @After public void down() { web.stop(0); Updater.replace(null); }
    Updater fresh() { Updater n = new Updater(app, "http://127.0.0.1:" + web.getAddress().getPort() + "/d/"); Updater.replace(n); return n; }
    static String sum(byte[] b) throws Exception { StringBuilder s = new StringBuilder(); for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x)); return s.toString(); }
    void json(String s) { files.put("latest.json", s.getBytes(StandardCharsets.UTF_8)); }
    void site(int code, String name, byte[] apk) throws Exception { files.put("DrvMode-F7-9.9.apk", apk); json("{\"versionCode\":" + code + ",\"versionName\":\"" + name + "\",\"file\":\"DrvMode-F7-9.9.apk\",\"size\":" + APK.length + ",\"sha256\":\"" + sum(APK) + "\",\"notes\":[\"Первое\",\"Второе\"]}"); }
    void archive(String pkg, int code) { PackageInfo i = new PackageInfo(); i.packageName = pkg; i.versionCode = code; ((ShadowPackageManager) ModeBarTest.Shadow(app.getPackageManager())).setPackageArchiveInfo(Updater.apk(app).getPath(), i); }
    Updater.State check() throws Exception { u.check(false); ModeBarTest.waitFor(() -> u.state() != Updater.State.CHECKING); return u.state(); }
    Updater.State get() throws Exception { u.download(); ModeBarTest.waitFor(() -> u.state() != Updater.State.DOWNLOADING); return u.state(); }

    @Test public void findsDownloadsAndRemembers() throws Exception {
        assertEquals(Updater.State.UNKNOWN, u.state()); assertTrue(u.isDue(System.currentTimeMillis()));
        assertEquals(Updater.State.AVAILABLE, check()); assertEquals("9.9", u.release().name); assertEquals("• Первое\n• Второе", u.release().notes); assertEquals("latest.json DrvModeF7", asked.get(0));
        long now = System.currentTimeMillis(); assertFalse(u.isDue(now)); assertTrue(u.isDue(now + Updater.CHECK_MS)); assertTrue("a clock that was ahead", u.isDue(now - 60000));
        assertEquals(Updater.State.READY, get()); assertEquals(100, u.percent()); assertArrayEquals(APK, java.nio.file.Files.readAllBytes(Updater.apk(app).toPath()));
        assertEquals("the same file is not fetched again", Updater.State.READY, check()); assertTrue(Updater.apk(app).delete()); assertEquals("the cache was emptied", Updater.State.AVAILABLE, u.state());
        assertEquals("known after a restart too", Updater.State.AVAILABLE, fresh().state()); assertTrue(Updater.of(app).hasNewer());
    }
    @Test public void ownVersionOrOlderIsNoUpdate() throws Exception {
        long own = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).getLongVersionCode(); Updater.apk(app).getParentFile().mkdirs(); assertTrue(Updater.apk(app).createNewFile());
        site((int) own, "2.10", APK); assertEquals(Updater.State.LATEST, check()); assertFalse(u.hasNewer()); assertFalse("the installed file is removed", Updater.apk(app).exists());
        site((int) own - 1, "2.5", APK); assertEquals(Updater.State.LATEST, check()); u.download(); assertEquals(Updater.State.LATEST, u.state());
    }
    @Test public void refusesWrongFiles() throws Exception {
        assertEquals(Updater.State.AVAILABLE, check()); byte[] bad = APK.clone(); bad[1000]++;
        for (byte[] b : new byte[][] {bad, Arrays.copyOf(APK, 1000), Arrays.copyOf(APK, APK.length + 5000)}) { files.put("DrvMode-F7-9.9.apk", b); assertEquals(Updater.State.FAILED, get()); assertEquals(R.string.update_error_file, u.error()); assertFalse(Updater.apk(app).exists()); assertEquals(Updater.State.AVAILABLE, check()); }
        files.put("DrvMode-F7-9.9.apk", APK); archive("com.other", 99); assertEquals(Updater.State.FAILED, get()); archive("com.haval.modebar", 98); check(); assertEquals(Updater.State.FAILED, get()); assertFalse(Updater.apk(app).exists());
        files.remove("DrvMode-F7-9.9.apk"); check(); assertEquals("redirects are not followed", Updater.State.FAILED, get());
        String good = new String(files.get("latest.json"), StandardCharsets.UTF_8);
        for (String s : new String[] {"<html>", "{}", good.replace("DrvMode-F7-9.9.apk", "https://other/x.apk"), good.replace("DrvMode-F7-9.9.apk", "../x.apk"), good.replace("" + APK.length, "999999999")}) { json(s); assertEquals(s, Updater.State.FAILED, check()); }
        web.stop(0); assertEquals(Updater.State.FAILED, check()); assertEquals(R.string.update_error_link, u.error());
        u = fresh(); u.check(true); ModeBarTest.waitFor(() -> u.state() != Updater.State.CHECKING); assertEquals("a look nobody asked for fails in silence", Updater.State.AVAILABLE, u.state());
    }
    @Test public void serviceLooksOnceADayUnlessSwitchedOff() throws Exception {
        ModeBarTest t = new ModeBarTest(); t.up(); Updater.replace(u); Prefs.of(app).edit().putBoolean(Prefs.UPDATE_CHECK, false).apply(); t.start(); ShadowLooper main = ModeBarTest.shadowOf(android.os.Looper.getMainLooper());
        main.idleFor(java.time.Duration.ofMillis(Updater.FIRST_MS + 1000)); assertTrue(asked.isEmpty()); Prefs.of(app).edit().putBoolean(Prefs.UPDATE_CHECK, true).apply();
        main.idleFor(java.time.Duration.ofMillis(Updater.RETRY_MS)); ModeBarTest.waitFor(() -> u.state() == Updater.State.AVAILABLE); assertEquals(1, asked.size()); main.idleFor(java.time.Duration.ofMillis(Updater.RETRY_MS * 3)); assertEquals(1, asked.size()); t.down();
    }
    @Test public void screenGoesFromCheckToTheInstaller() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); Button b = a.findViewById(R.id.update_button); TextView s = a.findViewById(R.id.update_state), n = a.findViewById(R.id.update_notes); ShadowLooper main = ModeBarTest.shadowOf(android.os.Looper.getMainLooper()); java.time.Duration second = java.time.Duration.ofMillis(1100);
        assertEquals("Установлена версия 2.10.", s.getText().toString()); assertEquals(View.GONE, n.getVisibility()); assertTrue(((Switch) a.findViewById(R.id.switch_update)).isChecked());
        b.performClick(); ModeBarTest.waitFor(() -> u.state() == Updater.State.AVAILABLE); main.idleFor(second); assertTrue(s.getText().toString(), s.getText().toString().startsWith("Есть версия 9.9, установлена 2.10.")); assertEquals("Скачать и установить", b.getText().toString()); assertEquals("• Первое\n• Второе", n.getText().toString());
        ShadowPackageManager pm = (ShadowPackageManager) ModeBarTest.Shadow(app.getPackageManager()); pm.setCanRequestPackageInstalls(false);
        b.performClick(); ModeBarTest.waitFor(() -> u.state() == Updater.State.READY); main.idleFor(second); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog(); assertTrue(d.isShowing()); ShadowActivity sa = Shadows.shadowOf(a); assertNull(sa.getNextStartedActivity());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); main.idle(); Intent right = sa.getNextStartedActivity(); assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, right.getAction()); assertEquals("package:com.haval.modebar", right.getDataString());
        pm.setCanRequestPackageInstalls(true); main.idleFor(second); assertNull("only on a tap", sa.getNextStartedActivity()); assertEquals("Установить", b.getText().toString()); b.performClick();
        Intent i = sa.getNextStartedActivity(); assertEquals(Intent.ACTION_INSTALL_PACKAGE, i.getAction()); assertTrue((i.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0); assertEquals("application/vnd.android.package-archive", i.getType());
        ApkProvider p = Robolectric.setupContentProvider(ApkProvider.class, "com.haval.modebar.update"); try (InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(p.openFile(i.getData(), "r"))) { byte[] got = new byte[APK.length]; new DataInputStream(in).readFully(got); assertArrayEquals(APK, got); }
        for (String[] w : new String[][] {{i.getDataString(), "rw"}, {"content://com.haval.modebar.update/../bar.xml", "r"}}) try { p.openFile(android.net.Uri.parse(w[0]), w[1]); fail(); } catch (FileNotFoundException e) { /* right */ }
        android.database.Cursor c = p.query(i.getData(), null, null, null, null); c.moveToFirst(); assertEquals(APK.length, c.getInt(1));
    }
}
