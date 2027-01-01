package com.haval.modebar;
import android.app.AlertDialog; import android.content.*; import android.graphics.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
/** Pictures of what is new in 3.2, in $RT/shots. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class V32ShotTest {
    @After public void clean() { SystemIcons.source = null; }
    @Test public void shots() throws Exception {
        SystemIcons.source = ShotTest::sysIcon; FloatTest f = new FloatTest(); f.up(); ModeBarTest t = f.t; SharedPreferences p = FloatTest.p(); ModeBarTest.allow(); ModeBarTest.apps(); t.start(); t.inset(60); f.w.push(V217Test.SEAT_HEAT, "2"); f.w.show(CarButton.STEER, CarButton.HEAT_DRIVER); p.edit().putBoolean(Prefs.FLOAT_MENU, true).putString(Prefs.FLOAT_WIDGET, "STEER").putString(Prefs.FLOAT_STONES, "STEER,HEAT_DRIVER,page_modes,page_climate,HEAT_WHEEL,page_apps,AUTO,page_seats,STEER").apply();
        Bitmap b = Bitmap.createBitmap(1760, 1100, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF3F5B70); String[] car = {"2", "0", "1"};
        for (int i = 0; i < 6; i++) { p.edit().putBoolean(Prefs.STEER_DOTS, i > 2).apply(); t.settle(); f.w.push(V217Test.STEER, car[i % 3]); c.save(); c.translate(20 + i * 290, 10); c.scale(2, 2); FloatShotTest.draw(c, f.w.row(BarPrefs.STEER), f.w.at(BarPrefs.STEER), 0, 0); c.translate(70, 0); FloatShotTest.draw(c, f.w.row(BarPrefs.HEAT), f.w.at(BarPrefs.HEAT), 0, 0); c.restore(); FloatShotTest.draw(c, FloatTest.handle(t), FloatTest.at(t, "handleParams"), 20 + i * 290, 150); if (i % 3 == 1) { FloatTest.open(t); FloatShotTest.draw(c, FloatTest.menu(t), FloatTest.at(t, "menuParams"), i / 3 * 880, 330); t.s.floatMenu().close(); } }
        FloatShotTest.save(b, "v32_steer.png"); MainActivity a = V210Test.open(); a.findViewById(R.id.page_modes).scrollTo(0, 330); ModeBarTest.png(a.findViewById(android.R.id.content), 1792, 1020, 0xFF16202D, "v32_modes.png"); a.findViewById(R.id.thanks).performClick(); ModeBarTest.png(((AlertDialog) ShadowDialog.getLatestDialog()).getWindow().getDecorView(), 560, 700, 0xFF16202D, "v32_thanks.png"); f.down();
    }
}
