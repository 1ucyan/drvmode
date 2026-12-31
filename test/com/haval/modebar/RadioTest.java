package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.media.browse.*; import android.media.session.*; import android.os.*; import android.service.media.*; import android.view.*; import android.widget.*; import java.lang.reflect.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** The radio of 2.24: the factory service behind a real media browser, the page, the user's stations, the settings. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class RadioTest {
    /** Lets everybody in and passes the commands of its session on, as the factory's one does. */
    public static class Factory extends MediaBrowserService {
        static final List<String> commands = new ArrayList<>(); static int clients; static java.util.function.BiConsumer<String, Bundle> car = (c, b) -> {};
        @Override public BrowserRoot onGetRoot(String p, int uid, Bundle hints) { clients++; return new BrowserRoot("**ROOT_RADIO**", null); }
        @Override public void onLoadChildren(String id, Result<List<MediaBrowser.MediaItem>> r) { r.sendResult(null); }
        static IBinder create() throws Exception {
            commands.clear(); clients = 0; car = (c, b) -> {}; Class<?> type = Class.forName("android.media.session.ISessionController"); Binder binder = new Binder();
            Object session = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
                switch (m.getName()) { case "asBinder": return binder; case "hashCode": return 1; case "equals": return p == a[0]; case "toString": return "session";
                    case "sendCommand": String c = null; Bundle b = null; ResultReceiver r = null; for (Object o : a) { if (o instanceof String && ((String) o).startsWith("CONTROLLER")) c = (String) o; if (o instanceof Bundle) b = (Bundle) o; if (o instanceof ResultReceiver) r = (ResultReceiver) o; }
                        assertNotNull("the service fails on a command without extras", b); assertNotNull(r); commands.add(c.replace("CONTROLLER_COMMAND_MEDIA_", "") + (b.isEmpty() ? "" : " " + b.getInt("bandType", -1) + " " + b.getInt("freq") + " " + b.getString("name"))); r.send(0, new Bundle()); car.accept(c, b); return null;
                    default: return m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == long.class ? (Object) 0L : null; } });
            Constructor<?> token = null; for (Constructor<?> c : MediaSession.Token.class.getDeclaredConstructors()) if (c.getParameterCount() == 1 && c.getParameterTypes()[0] == type) token = c; token.setAccessible(true);
            Factory s = Robolectric.buildService(Factory.class).create().get(); s.setSessionToken((MediaSession.Token) token.newInstance(session)); return s.onBind(new Intent(MediaBrowserService.SERVICE_INTERFACE));
        }
    }
    static final String SAVED = "[{\"index\":0,\"band\":0,\"freq\":87900,\"ps\":\"\"},{\"index\":1,\"band\":0,\"freq\":90000,\"ps\":\"HOBOE\"},{\"index\":3,\"band\":0,\"freq\":102800,\"ps\":\"\"},{\"index\":2,\"band\":0,\"freq\":105400,\"ps\":\"EUROPA\"}]";
    static final String FOUND = "[{\"band\":0,\"freq\":87900,\"pi\":29186,\"ps\":\" ENERGY \",\"pty\":10},{\"band\":0,\"freq\":88700,\"pi\":0,\"ps\":\"\"},{\"band\":0,\"freq\":104700,\"pi\":0,\"ps\":\"\"},{\"band\":0,\"freq\":107400,\"pi\":1,\"ps\":\"RADIO 29\"}]";
    static String station(int freq, String ps) { return "{\"band\":0,\"freq\":" + freq + ",\"pi\":0,\"ps\":\"" + ps + "\",\"pty\":0,\"stereo\":0,\"strength\":1,\"tp\":0}"; }
    FloatTest f = new FloatTest(); V217Test w = f.w; ModeBarTest t = f.t;
    @Before public void up() throws Exception {
        f.up(); IBinder b = Factory.create(); ModeBarTest.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(RadioLink.SERVICE, b);
        String[] car = {Radio.STATION, station(105400, "EUROPA  "), Radio.PLAYING, "[1]", Radio.SEEKING, "[0]", Radio.FACTORY, SAVED, Radio.FOUND, FOUND}; for (int i = 0; i < car.length; i += 2) t.car.cache.put(car[i], car[i + 1]);
    }
    @After public void down() { f.down(); }
    /** Does what the car did on 25.12.2026, but at once. */
    void obeys() { Factory.car = (c, b) -> { try { if (c.equals(Radio.TUNE)) { t.car.push(Radio.SEEKING, "[1]"); t.car.push(Radio.STATION, station(b.getInt("freq"), "")); t.car.push(Radio.SEEKING, "[0]"); t.car.push(Radio.PLAYING, "[1]"); } else if (c.equals(Radio.PLAY) || c.equals(Radio.PAUSE)) t.car.push(Radio.PLAYING, c.equals(Radio.PLAY) ? "[1]" : "[0]"); } catch (RemoteException e) { throw new AssertionError(e); } }; }
    List<String> commands() throws Exception { f.v.settle(); List<String> l = new ArrayList<>(Factory.commands); Factory.commands.clear(); return l; }
    static List<String> list(String... s) { return Arrays.asList(s); }
    void open() throws Exception { t.start(); f.on(); FloatTest.open(t); f.go(FloatMenu.Page.RADIO); }
    MenuItem centre() { return f.item(MenuItem.Role.CENTRE); }
    MenuItem seekUp() { return f.item(MenuItem.Role.SEEK_UP); }
    MenuItem seekDown() { return f.item(MenuItem.Role.SEEK_DOWN); }
    MenuItem pause() { return f.item(MenuItem.Role.PAUSE); }
    void hold(MenuItem item) throws Exception { float[] at = FloatTest.place(t, item); FloatTest.touch(FloatTest.menu(t), 0, at[0], at[1]); w.wait((int) MenuViews.HOLD_MS + 50); FloatTest.touch(FloatTest.menu(t), 1, at[0], at[1]); f.v.settle(); }
    String ring() { StringBuilder s = new StringBuilder(); for (int i = 0; i < Radio.PLACES; i++) { MenuItem m = f.around(i); s.append(m.kind == MenuItem.Kind.EMPTY ? "+" : m.value + " " + m.name + (m.on ? "*" : "")).append("|"); } return s.toString(); }

    @Test public void page() throws Exception {
        obeys(); open(); assertEquals("105,4", centre().value); assertEquals("EUROPA", centre().name); assertEquals("what the car's own screen has, the names from what was found", "87,9 ENERGY|90,0 HOBOE|102,8 null|105,4 EUROPA*|+|+|", ring()); assertEquals(6, f.count()); assertEquals("the six, the middle, the search, the pause, the way back", 12, f.items().size());
        assertEquals("nobody is called before the first tap", 0, Factory.clients); f.tap(f.around(1), 0); assertEquals(list("PLAY_FROM_ID 0 90000 HOBOE"), commands()); assertEquals(1, Factory.clients); assertEquals("90,0", centre().value); assertEquals("HOBOE", centre().name); assertTrue(f.around(1).on); assertFalse(f.around(3).on);
        f.tap(centre(), -80); assertEquals("up is the next one", list("PLAY_FROM_ID 0 102800 "), commands()); f.tap(centre(), 80); f.tap(centre(), 80); f.tap(centre(), 80); assertEquals("around the end, past the free ones", list("PLAY_FROM_ID 0 90000 HOBOE", "PLAY_FROM_ID 0 87900 ENERGY", "PLAY_FROM_ID 0 105400 EUROPA"), commands());
        f.tap(pause(), 0); f.tap(pause(), 0); assertEquals(list("PAUSE", "PLAY"), commands()); assertEquals("one connection for all", 1, Factory.clients); assertTrue("nothing past the service", f.v.sets().isEmpty()); w.wait(9000); assertTrue(f.v.sets().isEmpty()); assertTrue(String.join("\n", DiagLog.lines()).contains("Служба радио ответила"));
    }
    @Test public void search() throws Exception {
        open(); assertEquals("one stone, down on the left", FloatTest.place(t, seekDown())[1], FloatTest.place(t, seekUp())[1], 0); assertTrue(FloatTest.place(t, seekDown())[0] < FloatTest.place(t, seekUp())[0]); f.tap(seekUp(), 0); assertEquals(list("SKIP_TO_NEXT"), commands()); w.push(Radio.SEEKING, "[1]"); w.push(Radio.STATION, station(105900, "")); assertEquals("105,9", centre().value); assertEquals("ищу…", centre().name); assertTrue(seekUp().on); assertFalse("only the way it goes", seekDown().on);
        hold(centre()); assertEquals("Дождитесь конца поиска", V27Test.toast()); assertNull(V217Test.p().getString(Prefs.RADIO_STATIONS, null)); w.push(Radio.STATION, station(107400, "")); w.push(Radio.SEEKING, "[0]"); assertEquals("RADIO 29", centre().name); w.wait(4500); assertTrue("it has moved, no more is needed", f.v.sets().isEmpty());
        w.push(Radio.STATION, station(99900, "")); assertEquals("держите: сохранить", centre().name); assertFalse(seekUp().on);
        f.tap(seekDown(), 0); assertEquals(list("SKIP_TO_PREVIOUS"), commands()); w.push(Radio.SEEKING, "[1]"); assertTrue(seekDown().on); assertFalse(seekUp().on); f.tap(seekDown(), 0); assertEquals("a tap while it searches stops it", list("SKIP_TO_PREVIOUS"), commands()); w.push(Radio.SEEKING, "[0]"); assertFalse(seekDown().on); w.wait(9000); w.push(Radio.SEEKING, "[1]"); assertTrue("begun on the car's own screen", seekUp().on && seekDown().on);
    }
    @Test public void saving() throws Exception {
        obeys(); open(); hold(centre()); assertEquals("Уже на камне: 105,4 EUROPA", V27Test.toast()); w.push(Radio.STATION, station(107400, "")); assertEquals("a finger held down does not tune", list(), commands()); hold(centre()); assertEquals("Сохранено: 107,4 RADIO 29", V27Test.toast()); assertEquals("87,9 ENERGY|90,0 HOBOE|102,8 null|105,4 EUROPA|107,4 RADIO 29*|+|", ring());
        w.push(Radio.STATION, station(104700, "")); f.tap(f.around(5), 0); assertEquals("a tap on a free one", "87,9 ENERGY|90,0 HOBOE|102,8 null|105,4 EUROPA|107,4 RADIO 29|104,7 null*|", ring()); w.push(Radio.STATION, station(88700, "")); hold(centre()); assertEquals("Свободных камней нет. Подержите палец на том, который заменить", V27Test.toast());
        hold(f.around(2)); assertEquals("in its place", "87,9 ENERGY|90,0 HOBOE|88,7 null*|105,4 EUROPA|107,4 RADIO 29|104,7 null|", ring()); hold(f.around(2)); assertEquals("Убрано с камня: 88,7", V27Test.toast()); assertTrue(ring().contains("HOBOE|+|105,4")); assertEquals(list(), commands());
        w.push(Radio.FACTORY, "[]"); assertTrue("the car's list does not matter any more", ring().startsWith("87,9 ENERGY|90,0 HOBOE|")); String json = SettingsFile.toJson(RuntimeEnvironment.getApplication(), V217Test.p()); assertTrue(json.contains(Prefs.RADIO_STATIONS));
    }
    @Test public void withoutStations() throws Exception { t.car.cache.put(Radio.FACTORY, "null"); open(); assertEquals("+|+|+|+|+|+|", ring()); f.tap(centre(), 80); f.tap(centre(), -80); assertEquals("the arrows search", list("SKIP_TO_PREVIOUS", "SKIP_TO_NEXT"), commands()); }
    @Test public void serviceSilent() throws Exception {
        open(); f.tap(f.around(0), 0); assertEquals("at once", "87,9", centre().value); assertTrue(f.around(0).on); w.wait(3900); assertTrue(f.v.sets().isEmpty()); w.wait(700); assertEquals("the car's own words", list(Radio.STATION + "={\"band\":0,\"freq\":87900}", Radio.CONTROL + "=1"), f.v.sets()); assertEquals("87,9", centre().value); w.wait(3500); assertNotEquals("Радио не ответило", V27Test.toast());
        t.car.carObeys = false; f.tap(pause(), 0); w.wait(1); MenuItem play = pause(); assertNotNull(play); w.wait(4100); assertEquals(list(Radio.CONTROL + "=0"), f.v.sets()); w.wait(3100); assertEquals("Радио не ответило", V27Test.toast());
    }
    @Test public void silentRadioAndNoService() throws Exception {
        t.car.cache.put(Radio.PLAYING, "[0]"); ModeBarTest.shadowOf(RuntimeEnvironment.getApplication()).declareComponentUnbindable(RadioLink.SERVICE); open(); f.tap(f.around(0), 0); assertEquals("87,9", centre().value); w.wait(4100); assertEquals("Радио не ответило", V27Test.toast()); assertEquals("back to what is", "105,4", centre().value); assertTrue("two sounds at once are worse than none", f.v.sets().isEmpty());
    }
    @Test public void strangeWords() throws Exception { for (String s : new String[] {"", "null", "[", "{}", "[1,2]"}) { t.car.cache.put(Radio.FACTORY, s); t.car.cache.put(Radio.STATION, s); } t.car.cache.put(Radio.PLAYING, "null"); open(); assertEquals("–", centre().value); hold(centre()); assertEquals("Радио ещё не сообщило станцию", V27Test.toast()); w.push(Radio.STATION, "{\"band\":1,\"freq\":999,\"ps\":\"\"}"); assertEquals("the other band", "–", centre().value); V217Test.p().edit().putString(Prefs.RADIO_STATIONS, "x").apply(); f.v.settle(); assertEquals("+|+|+|+|+|+|", ring()); t.car.death.binderDied(); f.v.settle(); assertNotNull(centre()); }
    @Test public void widgetAndStone() throws Exception {
        t.start(); f.on(); V217Test.p().edit().putString(Prefs.FLOAT_WIDGET, "page_radio").putString(Prefs.FLOAT_STONES, "TEMP_DRIVER,page_radio").apply(); f.v.settle(); assertEquals("105,4", FloatTest.handle(t).widget().value); assertEquals("EUROPA", FloatTest.handle(t).widget().name); w.push(Radio.PLAYING, "[0]"); assertNull(FloatTest.handle(t).widget().value); assertNotNull(FloatTest.handle(t).widget().icon);
        FloatTest.open(t); assertNull(f.stone(1).value); w.push(Radio.PLAYING, "[1]"); assertEquals("105,4", f.stone(1).value); f.tap(f.stone(1), 0); assertEquals("EUROPA", centre().name);
    }
    @Test public void settings() throws Exception {
        t.start(); MainActivity a = V210Test.open(); ModeBarTest.tab(a, 8); a.findViewById(R.id.float_page_radio).performClick(); MenuEditor e = (MenuEditor) ((ViewGroup) a.findViewById(R.id.float_editor)).getChildAt(0); assertEquals(12, e.items().size()); assertEquals("ENERGY", e.items().get(1).name);
        FloatTest.press(e, e.items().get(0)); assertEquals("Здесь станция, которую слышно. Стрелки листают ваши станции", V27Test.toast()); FloatTest.press(e, e.items().get(7)); assertEquals("Поиск и пауза не меняются", V27Test.toast());
        FloatTest.press(e, e.items().get(3)); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); EditText freq = d.findViewById(R.id.station_freq), name = d.findViewById(R.id.station_name); assertEquals("102,8", freq.getText().toString()); assertEquals("", name.getText().toString()); name.setText(" Гараж "); d.getButton(-1).performClick(); f.v.settle(); assertFalse(d.isShowing()); assertEquals("Гараж", e.items().get(3).name);
        FloatTest.press(e, e.items().get(5)); d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); freq = d.findViewById(R.id.station_freq); freq.setText("10"); d.getButton(-1).performClick(); assertEquals("Частота от 87,5 до 108,0", V27Test.toast()); assertTrue(d.isShowing()); GridLayout g = d.findViewById(R.id.station_list); assertEquals("four and a filler", 5, g.getChildCount()); assertEquals("107,4\nRADIO 29", ((TextView) g.getChildAt(3)).getText().toString()); g.getChildAt(3).performClick(); d.getButton(-1).performClick(); f.v.settle(); assertEquals("107,4", e.items().get(5).value); assertEquals("RADIO 29", e.items().get(5).name);
        FloatTest.press(e, e.items().get(1)); d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); d.getButton(-3).performClick(); f.v.settle(); assertEquals(MenuItem.Kind.EMPTY, e.items().get(1).kind); assertEquals("a name of the user's own on the menu", "Гараж", t.s.radio().nameOf(102800));
        for (String[] x : new String[][] {{"105,4", "105400"}, {"105.43", "105400"}, {"87,5", "87500"}, {"108", "108000"}, {"108,1", "0"}, {"", "0"}, {"1О5", "0"}}) assertEquals(x[0], Integer.parseInt(x[1]), StationDialog.parse(x[0]));
    }
}
