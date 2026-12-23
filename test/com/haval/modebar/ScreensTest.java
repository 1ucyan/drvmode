package com.haval.modebar;
import static org.junit.Assert.*;
import android.provider.Settings; import android.app.AlertDialog; import android.content.SharedPreferences; import android.graphics.*; import android.graphics.drawable.*; import android.view.*; import android.widget.*; import java.io.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
/** Pictures of every tab and window for people, in $RT/shots/screens. App icons come from $RT/../shoticons, if there. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1792dp-h1020dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreensTest {
    static final int W = 1792, H = 1020; static final File DIR = new File(System.getProperty("shots"), "screens");
    MainActivity a;
    @After public void clean() { SystemIcons.source = null; }
    static void app(String pkg, String label, boolean system, String icon) {
        ModeBarTest.install(pkg, label, system, true); Bitmap from = icon.startsWith("ic_") ? ((BitmapDrawable) ShotTest.sysIcon(icon)).getBitmap() : BitmapFactory.decodeFile(System.getProperty("shots") + "/../../shoticons/" + icon); assertNotNull(icon, from);
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Path p = new Path(); p.addRoundRect(0, 0, 192, 192, 44, 44, Path.Direction.CW); c.clipPath(p); if (icon.startsWith("ic_")) c.drawColor(0xFF2B4058); c.drawBitmap(from, null, new Rect(0, 0, 192, 192), new Paint(Paint.FILTER_BITMAP_FLAG));
        ((ShadowPackageManager) ModeBarTest.Shadow(RuntimeEnvironment.getApplication().getPackageManager())).setApplicationIcon(pkg, new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), b));
    }
    void shot(String name, AlertDialog d) throws Exception {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); View root = a.findViewById(android.R.id.content); ModeBarTest.lay(root, W, H); Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Drawable bg = a.getDrawable(R.drawable.window); bg.setBounds(0, 0, W, H); bg.draw(c); root.draw(c);
        if (d != null) { View v = d.getWindow().getDecorView(); int w = d.getWindow().getAttributes().width; assertTrue(w > 0); v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.AT_MOST)); v.layout(0, 0, w, v.getMeasuredHeight()); c.drawColor(0x99000000); c.translate((W - w) / 2, (H - v.getHeight()) / 2); v.draw(c); assertEquals("white title", Color.WHITE, title(v).getCurrentTextColor()); for (Button x : new Button[] {d.getButton(-1), d.getButton(-2), d.getButton(-3)}) if (x != null && x.getVisibility() == View.VISIBLE) { Rect r = new Rect(); assertTrue(x.getLocalVisibleRect(r)); assertEquals("button not cut", 52, r.height()); } d.dismiss(); }
        DIR.mkdirs(); try (OutputStream o = new FileOutputStream(new File(DIR, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    /** The title is the first text of the window. */
    static TextView title(View v) { if (v instanceof TextView) return (TextView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = title(((ViewGroup) v).getChildAt(i)); if (t != null) return t; } return null; }
    void tab(int i, int page, String name) throws Exception {
        ModeBarTest.tab(a, i); shot(name, null); View p = a.findViewById(page); if (p instanceof ScrollView && p.canScrollVertically(1)) { p.scrollTo(0, 100000); shot(name + " (низ)", null); p.scrollTo(0, 0); }
    }
    static View sign(ModeBarTest t) { return (View) ModeBarTest.get(ModeBarTest.get(t.s, "updateButton"), "row"); }
    /** Both rows on the status bar, for every set of icons, twice the size. */
    void panel(ModeBarTest t) throws Exception {
        IconPack[] packs = IconPack.values(); Bitmap b = Bitmap.createBitmap(1500, packs.length * 130, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF14506B); c.scale(2, 2); SharedPreferences p = Prefs.of(RuntimeEnvironment.getApplication());
        for (int i = 0; i < packs.length; i++) { p.edit().putString("icon_pack", packs[i].number).putString("seat_icon_pack", packs[i].number).apply(); t.settle(); for (View v : new View[] {t.bar(), V27Test.seats(t), sign(t)}) { WindowManager.LayoutParams l = v == t.bar() ? t.lp() : v == sign(t) ? (WindowManager.LayoutParams) ModeBarTest.get(ModeBarTest.get(t.s, "updateButton"), "params") : V27Test.seatParams(t); ModeBarTest.lay(v, l.width, l.height); c.save(); c.translate(ModeBarTest.x(l) - 170, i * 65); v.draw(c); c.restore(); } }
        try (OutputStream o = new FileOutputStream(new File(DIR, "Панель – все наборы.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } p.edit().remove("icon_pack").remove("seat_icon_pack").apply(); t.settle();
    }
    static AlertDialog last() { return (AlertDialog) ShadowDialog.getLatestDialog(); }
    AlertDialog picker() throws Exception { AlertDialog d = last(); ListView l = d.findViewById(R.id.picker_list); ModeBarTest.waitFor(() -> l.getCount() >= 5); return d; }
    @Test public void screens() throws Exception {
        SystemIcons.source = ShotTest::sysIcon; app("ru.yandex.yandexnavi", "Яндекс Навигатор", false, "navi.png"); app("ru.yandex.music", "Яндекс Музыка", false, "music.png");
        app("com.gwm.app.car.media", "Media Center", true, "ic_dock_media_normal"); app("com.gwm.app.launcher", "GwmLauncher", true, "ic_dock_home_normal"); app("com.gwm.app.carphone", "Телефон", true, "ic_dock_unlink_normal");
        ((ShadowPackageManager) ModeBarTest.Shadow(RuntimeEnvironment.getApplication().getPackageManager())).setApplicationIcon("com.haval.modebar", RuntimeEnvironment.getApplication().getDrawable(R.mipmap.ic_drvmode));
        ModeBarTest t = new ModeBarTest(); t.up(); ModeBarTest.allow(); t.start(); t.inset(60); t.car.push(ModeBarTest.DM, "1"); t.car.push("car.basic.gear_status", "3"); t.settle();
        SharedPreferences p = Prefs.of(RuntimeEnvironment.getApplication()); p.edit().putString(MenuButton.NAVIGATION.appKey(), "ru.yandex.yandexnavi").putString(MenuButton.NAVIGATION.longAppKey(), "ru.yandex.music").putString(Prefs.WHEEL_HOLD, "CLIMATE").putString(Prefs.WHEEL_DOUBLE, "NEXT_MODE").putString(WheelButton.LIM.hold, "CAMERA").putString(WheelButton.STAR.hold, "APP").putString(WheelButton.STAR.holdApp, "ru.yandex.yandexnavi").putBoolean("seat_visible", true).putBoolean(Prefs.NAV_BUTTONS, true).putBoolean(Prefs.GESTURES, true).putBoolean(Prefs.MENU_BUTTON, true).putStringSet(Prefs.MENU_HIDDEN_IN, java.util.Collections.singleton("ru.yandex.yandexnavi")).apply(); t.settle();
        a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ListView apps = a.findViewById(R.id.apps_list); ModeBarTest.waitFor(() -> apps.getCount() >= 5);
        tab(0, R.id.page_modes, "1 Режимы вождения"); tab(1, R.id.page_seats, "2 Режимы кресла"); tab(2, R.id.page_shortcuts, "3 Ярлыки меню"); tab(3, R.id.page_dock, "4 Скрытие меню"); tab(4, R.id.page_nav, "5 Кнопки и жесты"); tab(5, R.id.page_wheel, "6 Кнопки руля"); tab(6, R.id.page_app, "7 Приложение"); V29Test.release(); panel(t); assertEquals(View.VISIBLE, sign(t).getVisibility());
        Prefs.of(RuntimeEnvironment.getApplication()); RuntimeEnvironment.getApplication().getSharedPreferences("update", 0).edit().putString("found", "{\"versionCode\":99,\"versionName\":\"3.0\",\"file\":\"a.apk\",\"size\":1,\"sha256\":\"\",\"notes\":[\"Док вместо бокового меню: маленькая капсула внизу экрана, раскрывается касанием.\",\"Кнопка Mute: двойное нажатие больше не выключает звук.\"]}").commit(); Updater.replace(new Updater(RuntimeEnvironment.getApplication(), "http://127.0.0.1:1/")); MainActivity before = a; a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.tab(a, 6); shot("7 Приложение – есть обновление", null); ModeBarTest.tab(a, 0); shot("1 Режимы – точка обновления", null); a = before; ModeBarTest.tab(a, 6);
        a.findViewById(R.id.reset_all).performClick(); shot("Окно – сброс настроек", last()); a.findViewById(R.id.diag_open).performClick(); shot("Окно – диагностика", last());
        ModeBarTest.tab(a, 2); View row = ((ViewGroup) a.findViewById(R.id.menu_buttons)).getChildAt(3); assertEquals("Яндекс Навигатор", ModeBarTest.text(row, R.id.button_app)); assertEquals("Яндекс Музыка", ModeBarTest.text(row, R.id.button_long));
        row.findViewById(R.id.cell_app).performClick(); shot("Окно – выбор приложения", picker()); row.findViewById(R.id.button_pick_icon).performClick(); shot("Окно – выбор значка", last());
        ModeBarTest.tab(a, 5); a.findViewById(R.id.wheel_hold).performClick(); AlertDialog d = last(); assertEquals(WheelAction.CLIMATE.ordinal(), d.getListView().getCheckedItemPosition()); shot("Окно – действие кнопки руля", d);
        t.down(); Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.WRITE_SECURE_SETTINGS"); Settings.Secure.putString(a.getContentResolver(), "enabled_accessibility_services", ""); V29Test.firstStart();
        a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); shot("Окно – первый запуск", last()); ModeBarTest.tab(a, 3); a.findViewById(R.id.lock_menu_button).performClick(); shot("Окно – системное право", last());
    }
}
