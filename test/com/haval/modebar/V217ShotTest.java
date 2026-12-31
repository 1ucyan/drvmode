package com.haval.modebar;
import android.content.SharedPreferences; import android.graphics.*; import android.view.*; import android.widget.ScrollView; import java.io.*; import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Pictures of the car functions on the bar, twice as large as on the car, and of their settings, in $RT/shots. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V217ShotTest {
    static void draw(Canvas c, View v, WindowManager.LayoutParams p) { if (v.getVisibility() != View.VISIBLE) return; v.measure(View.MeasureSpec.makeMeasureSpec(p.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(p.height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, p.width, p.height); c.save(); c.translate(ModeBarTest.x(p), 0); v.draw(c); c.restore(); }
    @Test public void shots() throws Exception {
        V217Test w = new V217Test(); w.up(); ModeBarTest t = w.t; ModeBarTest.allow(); t.start(); t.inset(60); SharedPreferences p = V217Test.p(); BarPrefs[] rows = {BarPrefs.STEER, BarPrefs.CLIMATE, BarPrefs.HEAT, BarPrefs.LIGHT};
        w.show(CarButton.values()); w.push(V217Test.SEAT_HEAT, "2"); w.push("car.comfort_setting.passenger_seat_ventilation_level_nine", "3"); w.push(V217Test.H + "auto_enable", "1");
        Bitmap b = Bitmap.createBitmap(1920, 6 * 140, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF322D2D); int y = 0;
        for (BarPrefs one : rows) { c.save(); c.translate(0, y); c.scale(1.9f, 1.9f); WindowManager.LayoutParams lp = w.at(one); c.translate(20 - ModeBarTest.x(lp), 0); draw(c, w.row(one), lp); c.restore(); y += 140; }
        SharedPreferences.Editor e = p.edit(); for (CarButton x : CarButton.values()) e.putBoolean(x.shownKey(), EnumSet.of(CarButton.AUTO, CarButton.TEMP_DRIVER, CarButton.TEMP_PASSENGER, CarButton.FRONT_BLOW, CarButton.FRONT_HEAT, CarButton.LIGHT_AUTO, CarButton.LIGHT_LOW).contains(x)); e.apply(); t.settle();
        c.save(); c.translate(0, y); draw(c, t.bar(), t.lp()); for (BarPrefs one : rows) draw(c, w.row(one), w.at(one)); c.restore(); y += 140; p.edit().putBoolean("seat_visible", true).putBoolean("show_7", false).apply(); t.settle(); c.save(); c.translate(0, y); draw(c, V27Test.seats(t), V27Test.seatParams(t)); draw(c, t.bar(), t.lp()); for (BarPrefs one : rows) draw(c, w.row(one), w.at(one)); c.restore();
        y = 700; int x = 1100; for (String state : new String[] {"2", "3", "5"}) { V211Test.cruise(t, state); View v = V211Test.cruiseRow(t); WindowManager.LayoutParams at = V211Test.cruiseAt(t); if (v.getVisibility() != View.VISIBLE) continue; c.save(); c.translate(x, 460); c.scale(1.9f, 1.9f); c.translate(-ModeBarTest.x(at), 0); draw(c, v, at); c.restore(); x += 260; }
        try (OutputStream o = new FileOutputStream(System.getProperty("shots") + "/car_panel.png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        MainActivity a = V210Test.open(); View root = a.findViewById(android.R.id.content); for (int i : new int[] {0, 2, 3, 4, 5}) { ModeBarTest.tab(a, i); ModeBarTest.png(root, 1792, 1020, 0xFF16202D, "car_tab_" + i + ".png"); } w.down();
    }
}
