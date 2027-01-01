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
    void site(int code, String name, byte[] apk) throws Exception { files.put("OneTap-9.9.apk", apk); json("{\"versionCode\":" + code + ",\"versionName\":\"" + name + "\",\"file\":\"OneTap-9.9.apk\",\"size\":" + APK.length + ",\"sha256\":\"" + sum(APK) + "\",\"notes\":[\"Первое\",\"Второе\"]}"); }
    void archive(String pkg, int code) { PackageInfo i = new PackageInfo(); i.packageName = pkg; i.versionCode = code; ((ShadowPackageManager) ModeBarTest.Shadow(app.getPackageManager())).setPackageArchiveInfo(Updater.apk(app).getPath(), i); }
    Updater.State check() throws Exception { return check(Updater.Source.MAIN); }
    Updater.State look() throws Exception { u.look(); ModeBarTest.waitFor(() -> u.state() != Updater.State.CHECKING); return u.state(); }
    Updater.State check(Updater.Source s) throws Exception { u.check(s); ModeBarTest.waitFor(() -> u.state() != Updater.State.CHECKING); return u.state(); }
    Updater.State get() throws Exception { u.download(); ModeBarTest.waitFor(() -> u.state() != Updater.State.DOWNLOADING); return u.state(); }

    @Test public void findsDownloadsAndRemembers() throws Exception {
        assertEquals(Updater.State.UNKNOWN, u.state()); assertTrue(u.isDue(System.currentTimeMillis()));
        assertEquals(Updater.State.AVAILABLE, check()); assertEquals("9.9", u.release().name); assertEquals("• Первое\n• Второе", u.release().notes); assertEquals("latest.json OneTap", asked.get(0));
        long now = System.currentTimeMillis(); assertFalse(u.isDue(now)); assertTrue(u.isDue(now + Updater.CHECK_MS)); assertTrue("a clock that was ahead", u.isDue(now - 60000));
        assertEquals(Updater.State.READY, get()); assertEquals(100, u.percent()); assertArrayEquals(APK, java.nio.file.Files.readAllBytes(Updater.apk(app).toPath()));
        assertEquals("the same file is not fetched again", Updater.State.READY, check()); assertTrue(Updater.apk(app).delete()); assertEquals("the cache was emptied", Updater.State.AVAILABLE, u.state());
        assertEquals("known after a restart too", Updater.State.AVAILABLE, fresh().state()); assertTrue(Updater.of(app).hasNewer());
    }
    @Test public void ownVersionOrOlderIsNoUpdate() throws Exception {
        long own = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).getLongVersionCode(); Updater.apk(app).getParentFile().mkdirs(); assertTrue(Updater.apk(app).createNewFile());
        site((int) own, "3.1", APK); assertEquals(Updater.State.LATEST, check()); assertFalse(u.hasNewer()); assertFalse("the installed file is removed", Updater.apk(app).exists());
        site((int) own - 1, "2.5", APK); assertEquals(Updater.State.LATEST, check()); u.download(); assertEquals(Updater.State.LATEST, u.state());
    }
    @Test public void refusesWrongFiles() throws Exception {
        assertEquals(Updater.State.AVAILABLE, check()); byte[] bad = APK.clone(); bad[1000]++;
        for (byte[] b : new byte[][] {bad, Arrays.copyOf(APK, 1000), Arrays.copyOf(APK, APK.length + 5000)}) { files.put("OneTap-9.9.apk", b); assertEquals(Updater.State.FAILED, get()); assertEquals(R.string.update_error_file, u.error()); assertFalse(Updater.apk(app).exists()); assertEquals(Updater.State.AVAILABLE, check()); }
        files.put("OneTap-9.9.apk", APK); archive("com.other", 99); assertEquals(Updater.State.FAILED, get()); archive("com.haval.modebar", 98); check(); assertEquals(Updater.State.FAILED, get()); assertFalse(Updater.apk(app).exists());
        files.remove("OneTap-9.9.apk"); check(); assertEquals("redirects are not followed", Updater.State.FAILED, get());
        String good = new String(files.get("latest.json"), StandardCharsets.UTF_8);
        for (String s : new String[] {"<html>", "{}", good.replace("OneTap-9.9.apk", "https://other/x.apk"), good.replace("OneTap-9.9.apk", "../x.apk"), good.replace("" + APK.length, "999999999")}) { json(s); assertEquals(s, Updater.State.FAILED, check()); }
        web.stop(0); assertEquals(Updater.State.FAILED, check()); assertEquals(R.string.update_error_main, u.error());
        u = fresh(); assertEquals("a look nobody asked for fails in silence", Updater.State.AVAILABLE, look());
    }
    @Test public void serviceLooksOnceADayUnlessSwitchedOff() throws Exception {
        ModeBarTest t = new ModeBarTest(); t.up(); Updater.replace(u); Prefs.of(app).edit().putBoolean(Prefs.UPDATE_CHECK, false).apply(); t.start(); ShadowLooper main = ModeBarTest.shadowOf(android.os.Looper.getMainLooper());
        main.idleFor(java.time.Duration.ofMillis(Updater.FIRST_MS + 1000)); assertTrue(asked.isEmpty()); Prefs.of(app).edit().putBoolean(Prefs.UPDATE_CHECK, true).apply();
        main.idleFor(java.time.Duration.ofMillis(Updater.RETRY_MS)); ModeBarTest.waitFor(() -> u.state() == Updater.State.AVAILABLE); assertEquals(1, asked.size()); main.idleFor(java.time.Duration.ofMillis(Updater.RETRY_MS * 3)); assertEquals(1, asked.size()); t.down();
    }
    @Test public void screenGoesFromCheckToTheInstaller() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); Button m = a.findViewById(R.id.update_check_main), r = a.findViewById(R.id.update_check_reserve); TextView s = a.findViewById(R.id.update_state), n = a.findViewById(R.id.update_notes); ShadowLooper main = ModeBarTest.shadowOf(android.os.Looper.getMainLooper()); java.time.Duration second = java.time.Duration.ofMillis(1100);
        assertEquals("Установлена версия 3.1.", s.getText().toString()); assertEquals(View.GONE, n.getVisibility()); assertTrue(((Switch) a.findViewById(R.id.switch_update)).isChecked());
        assertEquals("Проверить обновления (основной)", m.getText().toString()); assertEquals("Проверить обновления (запасной)", r.getText().toString());
        u.look(); ModeBarTest.waitFor(() -> u.state() == Updater.State.AVAILABLE); main.idleFor(second); assertTrue(m.isEnabled()); assertTrue(s.getText().toString(), s.getText().toString().startsWith("Есть версия 9.9, установлена 3.1.")); main.idleFor(second); assertEquals("nothing is downloaded unasked", Updater.State.AVAILABLE, u.state()); assertEquals("• Первое\n• Второе", n.getText().toString());
        ShadowPackageManager pm = (ShadowPackageManager) ModeBarTest.Shadow(app.getPackageManager()); pm.setCanRequestPackageInstalls(false);
        m.performClick(); assertFalse(m.isEnabled()); assertFalse(r.isEnabled()); ModeBarTest.waitFor(() -> { main.idleFor(second); return u.state() == Updater.State.READY; }); main.idleFor(second); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog(); assertTrue(d.isShowing()); ShadowActivity sa = Shadows.shadowOf(a); assertNull(sa.getNextStartedActivity());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); main.idle(); Intent right = sa.getNextStartedActivity(); assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, right.getAction()); assertEquals("package:com.haval.modebar", right.getDataString());
        pm.setCanRequestPackageInstalls(true); main.idleFor(second); assertNull("only on a tap", sa.getNextStartedActivity()); assertEquals("Версия 9.9 скачана. Чтобы установить её, нажмите любую из кнопок.", s.getText().toString()); r.performClick();
        Intent i = sa.getNextStartedActivity(); assertEquals(Intent.ACTION_INSTALL_PACKAGE, i.getAction()); assertTrue((i.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0); assertEquals("application/vnd.android.package-archive", i.getType());
        ApkProvider p = Robolectric.setupContentProvider(ApkProvider.class, "com.haval.modebar.update"); try (InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(p.openFile(i.getData(), "r"))) { byte[] got = new byte[APK.length]; new DataInputStream(in).readFully(got); assertArrayEquals(APK, got); }
        for (String[] w : new String[][] {{i.getDataString(), "rw"}, {"content://com.haval.modebar.update/../bar.xml", "r"}}) try { p.openFile(android.net.Uri.parse(w[0]), w[1]); fail(); } catch (FileNotFoundException e) { /* right */ }
        android.database.Cursor c = p.query(i.getData(), null, null, null, null); c.moveToFirst(); assertEquals(APK.length, c.getInt(1));
    }
    /** Yandex Disk as it answers: a list of names, an address for each file, and a redirect on the way to it. */
    final class Disk implements AutoCloseable {
        final Map<String, byte[]> has = new ConcurrentHashMap<>(); final List<String> log = new CopyOnWriteArrayList<>(); final HttpServer s; volatile String away; volatile boolean down; final String base;
        Disk() throws Exception {
            s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0); base = "http://127.0.0.1:" + s.getAddress().getPort();
            s.createContext("/", x -> { String path = x.getRequestURI().getPath(), q = String.valueOf(x.getRequestURI().getQuery()); byte[] b = null; int code = 200;
                if (down) { code = 429; b = "{}".getBytes(); }
                else if (path.equals("/api")) { log.add("list"); assertTrue(q, q.contains("public_key=" + Updater.FOLDER)); StringBuilder j = new StringBuilder("{\"_embedded\":{\"items\":["); String c = ""; for (String n : has.keySet()) { j.append(c).append("{\"name\":\"").append(n).append("\"}"); c = ","; } b = j.append("]}}").toString().getBytes(StandardCharsets.UTF_8); }
                else if (path.equals("/api/download")) { String n = q.substring(q.indexOf("path=/") + 6); if (!has.containsKey(n)) { code = 404; b = "{}".getBytes(); } else b = ("{\"href\":\"" + base + "/get/" + n + "\"}").getBytes(); }
                else if (path.startsWith("/get/")) { x.getResponseHeaders().add("Location", away != null ? away : "/file/" + path.substring(5)); code = 302; }
                else { log.add(path.substring(6)); b = has.get(path.substring(6)); }
                x.sendResponseHeaders(code, b == null ? -1 : b.length); if (b != null) try (OutputStream o = x.getResponseBody()) { o.write(b); } catch (IOException e) { /* the app hung up */ } x.close(); });
            s.start();
        }
        Updater app() { Updater n = new Updater(app, "http://127.0.0.1:" + web.getAddress().getPort() + "/d/", base + "/api"); Updater.replace(n); return n; }
        void put(int code) throws Exception { site(code, "9.9", APK); has.put("latest-" + code + ".json", files.get("latest.json")); has.put("OneTap-9.9.apk", APK); }
        @Override public void close() { s.stop(0); }
    }
    static final Updater.Source MAIN = Updater.Source.MAIN, RESERVE = Updater.Source.RESERVE;
    void version(String name) { Shadows.shadowOf(app.getPackageManager()).getInternalMutablePackageInfo(app.getPackageName()).versionName = name; }
    long own() throws Exception { return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).getLongVersionCode(); }
    @Test public void eachButtonAsksItsOwnPlace() throws Exception {
        try (Disk d = new Disk()) {
            d.put(99); d.has.put("latest-9.json", "{}".getBytes()); d.has.put("test-98.json", "{}".getBytes()); d.has.put("latest-100.json.bak", "{}".getBytes()); site((int) own(), "3.1", APK); u = d.app();
            assertEquals(Updater.State.LATEST, check(MAIN)); assertEquals(MAIN, u.heard()); assertTrue("the disk is not touched", d.log.isEmpty()); assertEquals(1, asked.size());
            assertEquals(Updater.State.AVAILABLE, check(RESERVE)); assertEquals("9.9", u.release().name); assertEquals(Arrays.asList("list", "latest-99.json"), d.log); assertEquals(1, asked.size());
            assertEquals("known from the other place", Updater.State.AVAILABLE, check(MAIN)); assertEquals("9.9", u.release().name); assertEquals(2, asked.size());
            assertEquals(Updater.State.AVAILABLE, check(RESERVE)); u = d.app(); assertEquals(Updater.State.AVAILABLE, u.state()); assertEquals(Updater.State.AVAILABLE, check(RESERVE)); assertEquals("a known version is not read again", Arrays.asList("list", "latest-99.json", "list", "list"), d.log);
            assertEquals(Updater.State.READY, get()); assertArrayEquals(APK, java.nio.file.Files.readAllBytes(Updater.apk(app).toPath())); assertEquals("from where it was found: " + asked, 2, asked.size());
            d.has.clear(); d.has.put("latest-" + own() + ".json", "{}".getBytes()); d.log.clear(); assertEquals(Updater.State.LATEST, check(RESERVE)); assertEquals(RESERVE, u.heard()); assertFalse(u.hasNewer()); assertEquals("nothing newer costs no download", Arrays.asList("list"), d.log); assertFalse(d.app().hasNewer());
            d.has.clear(); assertEquals("an empty folder", Updater.State.LATEST, check(RESERVE));
        }
    }
    @Test public void aLookByItselfAsksBoth() throws Exception {
        try (Disk d = new Disk()) {
            d.put(99); d.has.put("test-99.json", d.has.remove("latest-99.json")); site((int) own() - 1, "2.18", APK); u = d.app(); assertEquals("a test version is not for this one", Updater.State.LATEST, look()); assertEquals(Arrays.asList("list"), d.log); d.log.clear(); version("3.0-test"); assertEquals("a test version is only on the disk", Updater.State.AVAILABLE, look()); assertEquals("test-99.json", d.log.get(1)); assertEquals("the site both times", 2, asked.size()); assertNull(u.heard());
            site(100, "9.9", APK); assertEquals(Updater.State.AVAILABLE, look()); assertEquals("the newest of both", 100, u.release().code); d.down = true; assertEquals(Updater.State.AVAILABLE, look()); assertEquals(MAIN, u.heard());
            site((int) own(), "3.1", APK); assertEquals("withdrawn", Updater.State.LATEST, look()); d.down = false; assertEquals(Updater.State.AVAILABLE, look()); assertEquals(99, u.release().code);
            d.down = true; assertEquals("not forgotten while the disk is silent", Updater.State.AVAILABLE, look()); long before = System.currentTimeMillis(); web.stop(0); app.getSharedPreferences("update", 0).edit().putLong("checked", 0).commit(); assertEquals(Updater.State.AVAILABLE, look()); assertTrue("asked again soon", u.isDue(before));
            d.down = false; assertEquals("the site is blocked", Updater.State.AVAILABLE, look()); assertEquals(RESERVE, u.heard()); assertFalse(u.isDue(System.currentTimeMillis()));
        }
    }
    @Test public void theOtherPlaceHelpsWithTheFile() throws Exception {
        try (Disk d = new Disk()) {
            d.put(99); u = d.app(); assertEquals(Updater.State.AVAILABLE, check(RESERVE)); assertTrue(asked.isEmpty()); d.down = true; assertEquals(Updater.State.READY, get()); assertEquals(1, asked.size());
            d.down = false; Updater.apk(app).delete(); d.away = "http://example.com/x.apk"; assertEquals("never away from the disk", Updater.State.READY, get()); assertEquals(2, asked.size());
            d.away = d.base + "/get/loop"; Updater.apk(app).delete(); assertEquals(Updater.State.READY, get()); assertEquals(3, asked.size()); d.away = null;
            byte[] bad = APK.clone(); bad[5]++; d.has.put("OneTap-9.9.apk", bad); Updater.apk(app).delete(); assertEquals("a spoiled file on the disk", Updater.State.READY, get()); assertEquals(4, asked.size()); assertArrayEquals(APK, java.nio.file.Files.readAllBytes(Updater.apk(app).toPath()));
            d.has.put("latest-120.json", files.get("latest.json")); assertEquals("a name that lies", Updater.State.FAILED, check(RESERVE)); assertEquals(R.string.update_error_file, u.error()); d.has.remove("latest-120.json"); d.has.put("OneTap-9.9.apk", APK);
            assertEquals(Updater.State.READY, check(MAIN)); files.remove("OneTap-9.9.apk"); Updater.apk(app).delete(); assertEquals("the disk for the site", Updater.State.READY, get());
            web.stop(0); Updater.apk(app).delete(); d.down = true; assertEquals(Updater.State.FAILED, get()); assertEquals(R.string.update_error_link, u.error()); assertFalse(Updater.apk(app).exists()); assertTrue("it can be tried again", u.hasNewer());
            assertEquals(Updater.State.FAILED, check(MAIN)); assertEquals(R.string.update_error_main, u.error()); assertEquals(Updater.State.FAILED, check(RESERVE)); assertEquals(R.string.update_error_reserve, u.error());
        }
    }
}
