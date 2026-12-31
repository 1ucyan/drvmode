package com.haval.modebar;
import android.graphics.*; import android.view.*; import java.io.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Pictures of the settings and of the status bar as they are on a wide screen, in $RT/shots. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w2736dp-h980dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WideShotTest {
    @After public void clean() { CarModel.forced = null; }
    static void window(String name) throws Exception {
        View v = ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getWindow().getDecorView(); int w = ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getWindow().getAttributes().width; Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(980, View.MeasureSpec.AT_MOST)); System.out.println(name + " " + w + "x" + v.getMeasuredHeight()); ModeBarTest.png(v, w, v.getMeasuredHeight(), 0xFF16202D, name);
    }
    @Test public void shots() throws Exception {
        CarModel.forced = CarModel.P134; ModeBarTest t = new ModeBarTest(); t.up(); ModeBarTest.allow(); t.start(); t.inset(100); t.car.push(ModeBarTest.DM, "8"); t.car.push("car.basic.gear_status", "3"); Prefs.of(t.s).edit().putBoolean("seat_visible", true).putString(Prefs.WHEEL_HOLD, "NEXT_MODE").apply(); t.settle();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); for (int i = 0; i < 13; i++) { ModeBarTest.tab(a, i); ModeBarTest.png(a.findViewById(android.R.id.content), 2736, 980, 0xFF16202D, "wide_" + i + ".png"); }
        a.findViewById(R.id.diag_open).performClick(); window("wide_diag.png"); a.findViewById(R.id.reset_all).performClick(); window("wide_reset.png"); ModeBarTest.tab(a, 10); a.findViewById(R.id.wheel_hold).performClick(); window("wide_wheel.png"); a.findViewById(R.id.wheel_double).performClick(); window("wide_wheel2.png");
        ModeBarTest.tab(a, 6); View row = ((ViewGroup) a.findViewById(R.id.menu_buttons)).getChildAt(0); row.findViewById(R.id.cell_app).performClick(); android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog(); android.widget.ListView l = d.findViewById(R.id.picker_list); ModeBarTest.waitFor(() -> l.getCount() >= 1); window("wide_picker.png"); row.findViewById(R.id.button_pick_icon).performClick(); window("wide_icons.png");
        Bitmap b = Bitmap.createBitmap(1440, 5 * 110, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF14506B); int y = 0;
        for (IconPack pack : IconPack.values()) { Prefs.of(t.s).edit().putString("icon_pack", pack.number).apply(); t.settle();
            for (View v : new View[] {t.mb(), V27Test.seats(t), t.bar()}) { WindowManager.LayoutParams p = v == t.mb() ? t.mlp() : v == t.bar() ? t.lp() : V27Test.seatParams(t); v.measure(View.MeasureSpec.makeMeasureSpec(p.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(p.height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, p.width, p.height); c.save(); int right = (int) ModeBarTest.get(t.s, "frameRight"); c.translate((p.gravity & Gravity.RIGHT) == Gravity.RIGHT ? right - p.x - p.width : p.x, y); v.draw(c); c.restore(); } y += 110; }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/wide_panel.png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } t.down();
    }
}
