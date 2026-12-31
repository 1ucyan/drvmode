package com.haval.modebar;
import static org.junit.Assert.*;
import android.content.*; import android.content.pm.*; import android.media.AudioManager; import android.os.*; import android.provider.Settings; import android.view.*; import android.widget.*;
import java.time.Duration; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;

/** What 2.7 adds: seat memory buttons, Mute without a break in the sound, long presses of the other wheel buttons. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V27Test {
    static final String KEY = "sys.other.keyevent_notify", GEAR = "car.basic.gear_status", SPEED = "car.basic.vehicle_speed", SEAT = "car.comfort.setting.chair_mem_posn_set_swt", FB = SEAT + "_fb", MUTED = "sys.settings.audio.media_mute_state";

    /** Answers like the decompiled HardKeyServiceImpl, as far as the default listeners go. */
    static class FakeHardKeys extends Binder {
        final Map<Integer, IBinder> listeners = new HashMap<>(); DeathRecipient death; int carMutes;
        @Override public void linkToDeath(DeathRecipient r, int f) { death = r; }
        @Override public boolean unlinkToDeath(DeathRecipient r, int f) { death = null; return true; }
        @Override protected boolean onTransact(int code, Parcel d, Parcel r, int f) throws RemoteException {
            d.enforceInterface("com.gwm.app.hardkey.IHardKeyService"); assertEquals("com.haval.modebar", d.readString());
            if (code == 1) { int[] keys = d.createIntArray(); IBinder b = d.readStrongBinder(); for (int k : keys) listeners.put(k, b); } else if (code == 2) listeners.values().remove(d.readStrongBinder()); else throw new AssertionError("must not displace others: " + code);
            assertEquals(0, d.dataAvail()); r.writeNoException(); return true;
        }
        boolean key(int key, int action) throws RemoteException {
            boolean done = false; IBinder l = listeners.get(key);
            if (l != null) { Parcel d = Parcel.obtain(), r = Parcel.obtain(); d.writeInterfaceToken("com.gwm.app.hardkey.IHardKeyListener"); d.writeInt(1); d.writeInt(action); d.writeInt(key); d.writeInt(0); d.writeInt(0); assertTrue(l.transact(1, d, r, 0)); r.readException(); done = r.readInt() != 0; }
            if (!done && key == 1006 && action == 1) carMutes++; return done;
        }
    }
    ModeBarTest t = new ModeBarTest(); FakeHardKeys keys = new FakeHardKeys();
    @Before public void up() { t.up(); t.car.cache.put(GEAR, "3"); t.car.cache.put(SPEED, "0.0"); t.car.cache.put(FB, "0"); t.car.cache.put(MUTED, "0"); }
    @After public void down() { t.down(); }
    SharedPreferences p() { return Prefs.of(RuntimeEnvironment.getApplication()); }
    static LinearLayout seats(ModeBarTest t) { return (LinearLayout) ModeBarTest.get(ModeBarTest.get(t.s, "seats"), "bar"); }
    static WindowManager.LayoutParams seatParams(ModeBarTest t) { return (WindowManager.LayoutParams) ModeBarTest.get(ModeBarTest.get(ModeBarTest.get(t.s, "seats"), "window"), "params"); }
    MuteKey mute() { return (MuteKey) ModeBarTest.get(t.s, "muteKey"); }
    void settle() { for (int i = 0; i < 2; i++) { ModeBarTest.shadowOf(((HandlerThread) ModeBarTest.get(mute(), "thread")).getLooper()).idle(); t.settle(); } }
    void main(long ms) { ModeBarTest.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); settle(); }
    /** Between two rows of buttons. */
    static int near(int one) { return Math.round(one * 2 / 3f); }
    static String toast() { return ShadowToast.getTextOfLatestToast(); }
    /** A wheel key as the car gives it: to the adapter's listeners and to the key service. */
    void key(int key, int action) throws Exception { t.car.push(KEY, "[" + key + "," + action + "]"); keys.key(key, action); settle(); }
    void click() throws Exception { key(1006, 0); main(100); key(1006, 1); main(100); }
    void hold(int key) throws Exception { key(key, 0); main(500); key(key, 2); main(550); key(key, 3); }
    List<String> sets() { List<String> r = new ArrayList<>(t.car.sets); t.car.sets.clear(); return r; }

    @Test public void seatButtonsAreOffAtFirst() { t.start(); assertEquals(View.GONE, seats(t).getVisibility()); p().edit().putBoolean("seat_visible", true).apply(); t.settle(); assertEquals(View.VISIBLE, seats(t).getVisibility());
        int one = t.lp().width / 6; assertEquals("first on the bar", 128 + one, ModeBarTest.x(seatParams(t))); assertEquals(4 * one, seatParams(t).width); assertEquals("the modes after them, two thirds of a button away", 128 + 5 * one + near(one), ModeBarTest.x(t.lp()));
        p().edit().putString(Prefs.BAR_ORDER, "MODES,SEATS").apply(); t.settle(); assertEquals("modes the user has put first", ModeBarTest.x(t.lp()) + 6 * one + near(one), ModeBarTest.x(seatParams(t))); p().edit().putString(Prefs.BAR_ORDER, "SEATS,MODES").apply(); t.settle(); assertEquals(128 + one, ModeBarTest.x(seatParams(t))); p().edit().putString(Prefs.BAR_ORDER, "MODES,SEATS").putInt("seat_indent", 900).apply(); t.settle(); assertEquals("in front of the seat the modes are first", 128 + one, ModeBarTest.x(t.lp())); p().edit().remove("seat_indent").remove(Prefs.BAR_ORDER).apply(); t.settle();
        p().edit().putBoolean("seat_show_2", false).apply(); t.settle(); assertEquals(View.GONE, seats(t).getChildAt(1).getVisibility()); assertEquals(t.lp().width / 2, seatParams(t).width); assertEquals("the modes stay", View.VISIBLE, t.bar().getVisibility()); }

    @Test public void onlyRecallCodesAndOnlyParked() throws Exception {
        t.start(); LinearLayout b = seats(t); for (int i = 0; i < 3; i++) { assertEquals(255, ((ImageView) b.getChildAt(i)).getImageAlpha()); b.getChildAt(i).performClick(); settle(); t.car.push(FB, String.valueOf(4 + i)); settle(); t.car.push(FB, "0"); settle(); }
        assertEquals(Arrays.asList(SEAT + "=4", SEAT + "=5", SEAT + "=6"), sets()); main(6000); assertNull("no messages", ShadowToast.getLatestToast());
        t.car.push(GEAR, "4"); settle(); assertEquals(115, ((ImageView) b.getChildAt(0)).getImageAlpha()); b.getChildAt(0).performClick(); settle(); assertEquals("Кресло двигается только в P на стоящей машине", toast()); assertTrue(sets().isEmpty());
        String[][] no = {{"0", "0.0"}, {"1", "0.0"}, {"3", "0.4"}, {"3", "12.5"}, {"3", "-1"}, {"3", ""}, {"3", "x"}, {"3", "NaN"}, {"", "0.0"}, {"404", "0"}};
        for (String[] v : no) { t.car.cache.put(GEAR, v[0]); t.car.cache.put(SPEED, v[1]); b.getChildAt(1).performClick(); settle(); assertTrue(v[0] + " " + v[1], sets().isEmpty()); }
        t.car.cache.remove(SPEED); t.car.cache.put(GEAR, "3"); b.getChildAt(1).performClick(); settle(); assertTrue("no speed", sets().isEmpty()); t.car.cache.put(SPEED, "0"); t.car.cache.remove(GEAR); b.getChildAt(1).performClick(); settle(); assertTrue("no gear", sets().isEmpty());
        for (SeatSlot s : SeatSlot.values()) assertTrue("never a saving code", s == SeatSlot.FOUR ? s.key.equals("car.comfort.setting.chair_rest_set_swt") && s.recallCode.equals("2") : s.key.equals(SEAT) && Arrays.asList("4", "5", "6").contains(s.recallCode)); assertEquals(4, SeatSlot.values().length);
    }
    @Test public void nothingIsWaitedFor() throws Exception {
        t.start(); for (List<String> k : t.car.listeners.values()) assertFalse(k.contains(FB)); seats(t).getChildAt(1).performClick(); settle(); seats(t).getChildAt(1).performClick(); settle(); assertEquals("every tap is a request", 2, sets().size()); main(10000); assertNull(ShadowToast.getLatestToast());
        t.car.denyWrite = true; seats(t).getChildAt(0).performClick(); settle(); assertEquals("Автомобиль не принял команду «Положение 1»", toast()); t.car.death.binderDied(); settle(); assertEquals(115, ((ImageView) seats(t).getChildAt(0)).getImageAlpha()); seats(t).getChildAt(0).performClick(); settle(); assertEquals("Нет связи с автомобилем", toast());
    }
    @Test public void seatSettings() throws Exception {
        t.start(); org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup().visible(); MainActivity a = c.get(); ModeBarTest.tab(a, 1); assertEquals(View.VISIBLE, a.findViewById(R.id.page_seats).getVisibility()); assertEquals("Сейчас включена P, кнопки работают", ModeBarTest.text(a.findViewById(R.id.page_seats), R.id.seat_state));
        a.findViewById(R.id.seat_visible).performClick(); t.settle(); assertEquals(View.VISIBLE, seats(t).getVisibility()); GridLayout g = a.findViewById(R.id.seat_slots); assertEquals(4, g.getChildCount()); g.getChildAt(0).performClick(); t.settle(); assertEquals(View.GONE, seats(t).getChildAt(0).getVisibility());
        LinearLayout packs = a.findViewById(R.id.seat_packs); assertEquals(5, packs.getChildCount()); assertEquals("Цифры 1 2 3", ModeBarTest.text(packs.getChildAt(2), R.id.pack_name)); assertEquals("Буквы N S E", ModeBarTest.text(((ViewGroup) a.findViewById(R.id.packs)).getChildAt(2), R.id.pack_name)); packs.getChildAt(3).performClick(); assertEquals("09", p().getString("seat_icon_pack", null)); assertNull("the modes keep theirs", p().getString("icon_pack", null));
        SeekBar place = a.findViewById(R.id.seat_slider_position).findViewById(R.id.slider_bar); place.setProgress(700); t.settle(); int x = ModeBarTest.x(seatParams(t)); assertEquals("from the side menu", 128 + 700, x);
        p().edit().putInt("gap", 7).putInt("icon_size", 60).putInt("button_width", 100).putInt("height", 70).putString("icon_pack", "10").putBoolean("dark_icons", true).putBoolean("hide_camera", false).apply(); a.findViewById(R.id.seat_as_modes).performClick(); ModeBarTest.shadowOf(Looper.getMainLooper()).idle(); t.settle();
        assertEquals("7 60 100 70 10 true false true 700", p().getInt("seat_gap", 0) + " " + p().getInt("seat_icon_size", 0) + " " + p().getInt("seat_button_width", 0) + " " + p().getInt("seat_height", 0) + " " + p().getString("seat_icon_pack", "") + " " + p().getBoolean("seat_dark_icons", false) + " " + p().getBoolean("seat_hide_camera", true) + " " + p().getBoolean("seat_hide_fullscreen", false) + " " + p().getInt("seat_indent", 0));
        assertEquals(70, seatParams(t).height); assertFalse("which buttons there are stays", Prefs.flag(p(), "seat_show_1")); Set<Integer> all = new HashSet<>(); for (SeatPack k : SeatPack.values()) for (SeatSlot s : SeatSlot.values()) { assertEquals("ic_seat_" + k.number + "_" + (s.ordinal() + 1), a.getResources().getResourceEntryName(k.icon(s))); all.add(k.icon(s)); } assertEquals(32, all.size());
        Bundle state = new Bundle(); c.saveInstanceState(state); MainActivity again = Robolectric.buildActivity(MainActivity.class).setup(state).get(); assertEquals("the section stays open", 1, ((SideTabs) again.findViewById(R.id.tabs)).selected());
        t.car.push(ModeBarTest.CAM, "1"); t.settle(); assertEquals("not hidden, as the modes", View.VISIBLE, seats(t).getVisibility()); p().edit().putBoolean("seat_hide_camera", true).apply(); t.settle(); assertEquals(View.GONE, seats(t).getVisibility()); assertEquals(View.VISIBLE, t.bar().getVisibility());
    }

    void mute(boolean service) throws Exception { if (service) ModeBarTest.Services.hardkey = keys; p().edit().putString(Prefs.WHEEL_DOUBLE, "CAMERA").apply(); t.start(); settle(); }
    static final String CAM = "sys.avm.preview_control_action=1";
    @Test public void doublePressKeepsTheSound() throws Exception {
        mute(true); assertEquals(Collections.singleton(1006), keys.listeners.keySet()); assertEquals("работает", mute().state());
        click(); click(); main(3000); assertEquals("the action and nothing with the sound", Arrays.asList(CAM), sets()); assertEquals(0, keys.carMutes);
        click(); assertTrue("not at once", sets().isEmpty()); main(500); assertEquals(Arrays.asList(MUTED + "=1"), sets()); main(3000); click(); main(500); assertEquals(Arrays.asList(MUTED + "=0"), sets());
        click(); click(); click(); main(500); assertEquals(Arrays.asList(CAM, MUTED + "=1"), sets()); hold(1006); main(3000); assertTrue("a long press is not muting", sets().isEmpty()); assertEquals(0, keys.carMutes);
        for (int k : new int[] {1000, 1005, 1007}) assertFalse(keys.key(k, 0)); assertTrue(mute().state(), t.s.diagnostics().contains("Перехват Mute: работает"));
    }
    @Test public void muteIsTheCarsWithoutADoubleAction() throws Exception {
        ModeBarTest.Services.hardkey = keys; p().edit().putString(Prefs.WHEEL_HOLD, "CAMERA").apply(); t.start(); settle(); assertTrue(keys.listeners.isEmpty()); click(); main(1000); assertEquals(1, keys.carMutes); assertTrue(sets().isEmpty());
        p().edit().putString(Prefs.WHEEL_DOUBLE, "CAMERA").apply(); settle(); assertFalse(keys.listeners.isEmpty()); p().edit().putString(Prefs.WHEEL_DOUBLE, "NONE").apply(); settle(); assertTrue("given back", keys.listeners.isEmpty()); click(); main(1000); assertEquals(2, keys.carMutes); assertTrue(sets().isEmpty());
    }
    @Test public void noAccessToTheService() throws Exception { mute(false); assertEquals("нет доступа к службе кнопок", mute().state()); click(); click(); main(1000); assertEquals("as before 2.7", Arrays.asList(CAM), sets()); assertEquals(2, keys.carMutes);
        ModeBarTest.Services.hardkey = keys; RuntimeEnvironment.getApplication().sendBroadcast(new Intent("com.gwm.intent.action.HARDKEY_SERVICE_START")); settle(); settle(); assertEquals("работает", mute().state()); }
    @Test public void aMuteThatFailsGivesTheButtonBack() throws Exception {
        mute(true); t.car.carObeys = false; click(); main(600); assertEquals(1, sets().size()); main(900); main(900); assertEquals("звук не переключился, кнопка возвращена машине", mute().state()); assertTrue(keys.listeners.isEmpty()); click(); main(1000); assertEquals(1, keys.carMutes); assertTrue(sets().isEmpty());
    }
    @Test public void callsLinkAndRestart() throws Exception {
        mute(true); AudioManager audio = (AudioManager) RuntimeEnvironment.getApplication().getSystemService(Context.AUDIO_SERVICE); audio.setMode(AudioManager.MODE_IN_CALL); click(); main(1000); assertEquals("in a call the button is the car's", 1, keys.carMutes); assertTrue(sets().isEmpty()); audio.setMode(AudioManager.MODE_NORMAL);
        IBinder.DeathRecipient d = keys.death; keys.listeners.clear(); d.binderDied(); settle(); assertTrue(keys.listeners.isEmpty()); ModeBarTest.shadowOf(((HandlerThread) ModeBarTest.get(mute(), "thread")).getLooper()).idleFor(Duration.ofMillis(5100)); settle(); assertFalse("registered again", keys.listeners.isEmpty());
        t.car.death.binderDied(); settle(); assertTrue("without the adapter the car mutes", keys.listeners.isEmpty()); t.pass(3100); settle(); assertFalse(keys.listeners.isEmpty()); Thread own = (Thread) ModeBarTest.get(mute(), "thread"); t.down(); t.ctl = null; own.join(5000); assertTrue("given back at the end", keys.listeners.isEmpty());
    }

    @Test public void otherWheelButtons() throws Exception {
        p().edit().putString(WheelButton.LIM.hold, "CAMERA").putString(WheelButton.DISTANCE.hold, "NEXT_MODE").apply(); t.start(); settle();
        hold(4002); assertEquals(Arrays.asList(CAM), sets()); hold(4003); assertEquals(Arrays.asList(ModeBarTest.DM + "=1"), sets()); hold(1007); hold(1005); hold(1003); assertTrue(sets().isEmpty());
        key(4002, 0); main(100); key(4002, 1); main(100); key(4002, 0); main(100); key(4002, 1); main(1000); assertTrue("short presses are the car's", sets().isEmpty()); assertEquals(WheelButton.LIM, t.s.lastWheelButton()); for (WheelButton b : WheelButton.values()) assertNotEquals("the voice button is not taken", 1005, b.code);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 10); View star = a.findViewById(R.id.wheel_star); assertEquals("Звёздочка", ModeBarTest.text(star, R.id.wheel_row_name)); assertNotNull(((ImageView) star.findViewById(R.id.wheel_key_image)).getDrawable()); assertEquals("Камера 360", ModeBarTest.text(a.findViewById(R.id.wheel_lim), R.id.wheel_row_action)); assertEquals(View.VISIBLE, a.findViewById(R.id.wheel_modes_card).getVisibility());
        WheelTest.pick(star, WheelAction.HOME); assertEquals("HOME", p().getString("wheel_star_hold", null)); assertTrue(ModeBarTest.text(a.findViewById(R.id.page_wheel), R.id.wheel_last).startsWith("Последнее нажатие: LIM, "));
    }
    static String scale() { return Settings.Global.getString(RuntimeEnvironment.getApplication().getContentResolver(), "transition_animation_scale"); }
    /** The car opens its settings on a long press of the star. */
    @Test public void starWindowIsClosedFirst() {
        ModeBarTest.allow(); Context app = RuntimeEnvironment.getApplication(); Settings.Global.putString(app.getContentResolver(), "transition_animation_scale", "0.5");
        List<String> log = new ArrayList<>(); String[] top = {"maps"}; ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.packageName = "gwm.settings"; r.activityInfo.name = "S"; ((ShadowPackageManager) ModeBarTest.Shadow(app.getPackageManager())).addResolveInfoForIntent(new Intent("com.gwm.settings.SETTINGS"), r);
        ShadowLooper l = ModeBarTest.shadowOf(Looper.getMainLooper()); StarWindow w = new StarWindow(app, new Handler(Looper.getMainLooper()), new StarWindow.Screen() { public String activePackage() { return top[0]; } public void back() { log.add("back " + scale()); top[0] = "maps"; } }); Runnable act = () -> log.add("act " + scale()); List<String> both = Arrays.asList("back 0", "act 0.5");
        w.onDown(); l.idleFor(Duration.ofMillis(200)); assertEquals("0.5", scale()); l.idleFor(Duration.ofMillis(200)); assertEquals("10", scale()); w.onHold(act); l.idleFor(Duration.ofMillis(100)); top[0] = "gwm.settings"; w.onWindow("other"); assertTrue(log.isEmpty()); w.onWindow("gwm.settings"); assertEquals("at once", 1, log.size()); w.onWindow("gwm.settings"); l.idleFor(Duration.ofMillis(5000)); assertEquals(both, log); log.clear();
        w.onDown(); l.idleFor(Duration.ofMillis(400)); w.onHold(act); w.onWindow("gwm.settings"); assertTrue("not active yet", log.isEmpty()); l.idleFor(Duration.ofMillis(100)); top[0] = "gwm.settings"; l.idleFor(Duration.ofMillis(300)); assertEquals(both, log); log.clear();
        w.onDown(); l.idleFor(Duration.ofMillis(400)); w.onHold(act); l.idleFor(Duration.ofMillis(5000)); assertEquals("no window", Arrays.asList("act 0.5"), log); log.clear(); top[0] = "gwm.settings"; w.onWindow("gwm.settings"); l.idleFor(Duration.ofMillis(1000)); assertTrue("later the settings are the user's", log.isEmpty());
        w.onDown(); w.onHold(act); assertEquals("open already: left alone", Arrays.asList("act 0.5"), log); log.clear(); top[0] = "maps";
        w.onDown(); l.idleFor(Duration.ofMillis(400)); w.onHold(act); w.onWindow("gwm.settings"); l.idleFor(Duration.ofMillis(1000)); assertEquals("not in front: no back into the user's app", Arrays.asList("act 0.5"), log); log.clear();
        w.onDown(); l.idleFor(Duration.ofMillis(400)); assertEquals("10", scale()); w.onShort(); assertEquals("0.5", scale()); top[0] = "gwm.settings"; w.onWindow("gwm.settings"); l.idleFor(Duration.ofMillis(5000)); assertTrue(log.isEmpty()); top[0] = "maps";
        w.onDown(); l.idleFor(Duration.ofMillis(400)); assertEquals("10", scale()); new Transitions(app); assertEquals("put back after a crash", "0.5", scale()); w.close();
        Settings.Global.putString(app.getContentResolver(), "transition_animation_scale", null); w.onDown(); l.idleFor(Duration.ofMillis(400)); assertEquals("10", scale()); l.idleFor(Duration.ofMillis(5000)); assertNull("never left slow", scale());
    }
    @Test public void starActsWithTheCarsLongPress() throws Exception {
        p().edit().putString(WheelButton.STAR.hold, "CAMERA").putString(WheelButton.LIM.hold, "CAMERA").apply(); t.start(); settle();
        key(1007, 0); main(600); assertTrue(sets().isEmpty()); key(1007, 2); assertEquals(Arrays.asList(CAM), sets()); key(1007, 2); main(1500); key(1007, 3); assertTrue("once a press", sets().isEmpty());
        key(4002, 0); main(600); key(4002, 2); assertTrue("the others wait for their second", sets().isEmpty()); main(500); assertEquals(1, sets().size()); key(4002, 3);
    }
}
