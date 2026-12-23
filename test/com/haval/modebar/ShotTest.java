package com.haval.modebar;
import android.graphics.*; import android.view.*; import java.io.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShotTest {
    static final String IC = System.getProperty("shots") + "/../../gwm/ic/res/drawable-w1776dp-h1020dp-v13/ic_statusbar_";
    /** Places icons as StatusIconContainer does: every view takes its width plus its paddings twice. */
    static float row(Canvas c, int top, boolean all) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.WHITE); p.setTextSize(26); float base = top + 30 - (p.ascent() + p.descent()) / 2, x = 1920 - 40;
        for (String s : new String[] {"23:38", "-28°C", "За бортом"}) { x -= p.measureText(s); c.drawText(s, x, base, p); x -= s.startsWith("-") ? 5 : 20; }
        x -= 8; String[] on = {"signal_4g_4", "wifi_4", "wireless_hotspot_disconnect", "bluetooth_disconnect", "wireless_charging", "navigation", "microphone", "usb", "notice", "dvr", "camera"};
        for (int i = 0; i < (all ? on.length : 7); i++) { Bitmap b = BitmapFactory.decodeFile(IC + on[i] + ".png"); int l = i == 0 ? 0 : 5, r = i == 0 ? 8 : 5; x -= b.getWidth() + 2 * (l + r); c.drawBitmap(b, x + l, top + 30 - b.getHeight() / 2f, null); }
        return x;
    }
    static android.graphics.drawable.Drawable sysIcon(String file) { File f = new File(System.getProperty("user.home") + "/.cache/haval/dockicons/out/1920x1080_HavalF7/" + file + ".png"); return f.exists() ? new android.graphics.drawable.BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), BitmapFactory.decodeFile(f.getPath())) : null; }
    @After public void clean() { SystemIcons.source = null; }
    @Test public void shots() throws Exception {
        MainActivity off = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.png(off.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "settings_off.png"); ModeBarTest.tab(off, 2); ModeBarTest.png(off.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "dock_tab_off.png"); off.finish();
        ModeBarTest.apps(); ModeBarTest t = new ModeBarTest(); t.up(); ModeBarTest.allow(); t.start(); t.inset(60); t.car.push(ModeBarTest.DM, "1"); t.settle();
        View bar = t.bar(); int w = t.lp().width, h = t.lp().height, x = ModeBarTest.x(t.lp()); System.out.println("bar x=" + x + ".." + (x + w) + " h=" + h);
        bar.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); bar.layout(0, 0, w, h);
        Bitmap m = Bitmap.createBitmap(1920, 130, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(m); c.drawColor(0xFF14506B);
        for (int i = 0; i < 2; i++) { System.out.println("factory row starts at " + row(c, i * 70, i == 1)); c.save(); c.translate(x, i * 70); bar.draw(c); c.restore(); }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/panel.png")) { m.compress(Bitmap.CompressFormat.PNG, 100, o); }
        Bitmap z = Bitmap.createBitmap(1320, 180, Bitmap.Config.ARGB_8888); Canvas q = new Canvas(z); Paint f = new Paint(Paint.FILTER_BITMAP_FLAG); q.drawBitmap(m, new Rect(x, 70, x + 312, 130), new Rect(0, 0, 624, 120), f); q.drawBitmap(m, new Rect(980, 70, 1320, 130), new Rect(640, 0, 1320, 120), f);
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/zoom.png")) { z.compress(Bitmap.CompressFormat.PNG, 100, o); }
        Bitmap mm = Bitmap.createBitmap(1040, 260, Bitmap.Config.ARGB_8888); Canvas mc = new Canvas(mm); mc.scale(4, 4); mc.drawColor(0xFF322D2D);
        for (int i = 0; i < 2; i++) { View v = t.mb(); v.measure(View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(60, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 128, 60); mc.save(); mc.translate(i * 130, 2); v.draw(mc); mc.restore(); v.performClick(); t.settle(); }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/menu.png")) { mm.compress(Bitmap.CompressFormat.PNG, 100, o); }
        Prefs.of(RuntimeEnvironment.getApplication()).edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").putBoolean(MenuButton.NAVIGATION.factoryIconKey(), true).putString(MenuButton.MUSIC.appKey(), "com.gwm.radio").apply();
        SystemIcons.source = ShotTest::sysIcon;
        Prefs.of(RuntimeEnvironment.getApplication()).edit().putString(MenuButton.NAVIGATION.appKey(), "ru.maps").putString(MenuButton.NAVIGATION.iconKey(), "navigation").putString(MenuButton.MUSIC.appKey(), "com.gwm.radio").putString(MenuButton.HOME.appKey(), "com.seena.app").putString(MenuButton.NAVIGATION.longAppKey(), "com.gwm.radio").putBoolean(MenuButton.HOME.factoryIconKey(), true).apply();
        MainActivity on = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "settings.png"); ModeBarTest.tab(on, 5); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "app_tab.png"); ModeBarTest.tab(on, 0); ((android.widget.ScrollView) on.findViewById(R.id.page_modes)).scrollTo(0, 5000); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "modes_bottom.png"); ((android.widget.ScrollView) on.findViewById(R.id.page_modes)).scrollTo(0, 0);
        Prefs.of(on).edit().putString(Prefs.WHEEL_HOLD, "CLIMATE").apply(); ModeBarTest.tab(on, 4); WheelTest.pick(on.findViewById(R.id.wheel_double), WheelAction.NEXT_MODE); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "wheel_tab.png");
        ModeBarTest.tab(on, 1); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "shortcuts_tab.png");
        ((android.view.ViewGroup) on.findViewById(R.id.menu_buttons)).getChildAt(4).findViewById(R.id.button_pick_icon).performClick(); android.app.AlertDialog pick = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); View pv = pick.getWindow().getDecorView(); ModeBarTest.png(pv, pv.getWidth(), pv.getHeight(), 0xFF303840, "icon_picker.png"); pick.dismiss();
        ModeBarTest.tab(on, 2); android.widget.ListView li = on.findViewById(R.id.apps_list); ModeBarTest.waitFor(() -> li.getCount() >= 4); li.performItemClick(null, 1, 1); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "dock_tab.png");
        Prefs.of(on).edit().putBoolean(Prefs.NAV_BUTTONS, true).putBoolean(Prefs.GESTURES, true).apply(); ModeBarTest.tab(on, 3); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "nav_tab.png");
        android.widget.ScrollView navScroll = (android.widget.ScrollView) on.findViewById(R.id.page_nav); navScroll.scrollTo(0, 10000); ModeBarTest.png(on.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "nav_tab_bottom.png");
        Bitmap nb = Bitmap.createBitmap(1300, 560, Bitmap.Config.ARGB_8888); Canvas nc = new Canvas(nb); nc.drawColor(0xFF6A7F95); int row = 0;
        for (NavDesign d : NavDesign.values()) { for (int k = 0; k < 2; k++) { NavBarView v = new NavBarView(on); v.set(d, k == 0 ? java.util.Arrays.asList(NavItem.values()) : java.util.Arrays.asList(NavItem.HOME, NavItem.BACK), 200, true); v.measure(0, 0); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight()); nc.save(); nc.translate(20 + k * 700, 10 + row * 110); v.draw(nc); nc.restore(); } row++; }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/nav_designs.png")) { nb.compress(Bitmap.CompressFormat.PNG, 100, o); }
        t.settle(); NavControls nav = t.s.navControls(); View bar2 = nav.bar(), strip = nav.strip(); Bitmap sc = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888); Canvas scc = new Canvas(sc); scc.drawColor(0xFF2C3E50);
        for (View v : new View[] {bar2, strip}) { WindowManager.LayoutParams p = (WindowManager.LayoutParams) v.getLayoutParams(); System.out.println("overlay " + p.getTitle() + " x=" + ModeBarTest.x(p) + " y=" + p.y + " " + p.width + "x" + p.height); v.measure(View.MeasureSpec.makeMeasureSpec(p.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(p.height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, p.width, p.height); scc.save(); scc.translate(ModeBarTest.x(p), p.y); scc.saveLayerAlpha(0, 0, p.width, p.height, Math.round(v.getAlpha() * 255)); v.draw(scc); scc.restore(); scc.restore(); }
        Bitmap crop = Bitmap.createBitmap(sc, 560, 880, 800, 200); try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/nav_overlay.png")) { crop.compress(Bitmap.CompressFormat.PNG, 100, o); }
        t.smb().show(ModeBarTest.dock()); View cv = t.covers().get(MenuButton.NAVIGATION); ModeBarTest.png(cv, 120, 160, 0, "cover.png");
        Bitmap k = Bitmap.createBitmap(440, 220, Bitmap.Config.ARGB_8888); Canvas kc = new Canvas(k); kc.drawColor(0xFF607080); int n = 0; for (int id : new int[] {R.mipmap.ic_drvmode, R.mipmap.ic_drvmode_round}) { android.graphics.drawable.Drawable d = on.getDrawable(id); System.out.println(d.getClass().getSimpleName()); d.setBounds(10 + n, 10, 210 + n, 210); d.draw(kc); n += 220; }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/icon.png")) { k.compress(Bitmap.CompressFormat.PNG, 100, o); }
        t.down();
    }
}
