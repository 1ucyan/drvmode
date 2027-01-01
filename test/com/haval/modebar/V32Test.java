package com.haval.modebar;
import static org.junit.Assert.*;
import android.view.*; import android.widget.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;

/** 3.2: the steering effort as a letter on the icon or as dots under it. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class V32Test {
    FloatTest f = new FloatTest(); V217Test w = f.w; ModeBarTest t = w.t; CarButton b = CarButton.STEER;
    @Before public void up() { w.up(); }
    @After public void down() { w.down(); }
    static android.content.SharedPreferences p() { return FloatTest.p(); }
    void bar(String letter, int dots) { assertEquals(letter, w.cell(b, 0).letter()); assertEquals(dots, w.cell(b, 0).level()); }
    void look(MenuItem i, String letter, int dots) { assertEquals(letter, i.letter); assertEquals(dots, i.dots); }

    @Test public void lettersOrDots() throws Exception {
        t.start(); p().edit().putString(Prefs.FLOAT_STONES, "STEER,AUTO").putString(Prefs.FLOAT_WIDGET, "STEER").apply(); f.on(); w.show(b); w.push(V217Test.STEER, "2"); FloatTest.open(t); bar("Л", -1); look(f.stone(0), "Л", -1); look(FloatTest.handle(t).widget(), "Л", -1); t.s.floatMenu().close();
        MainActivity a = V210Test.open(); ViewGroup looks = a.findViewById(R.id.steer_looks); assertEquals(2, looks.getChildCount()); View letters = looks.getChildAt(0), dots = looks.getChildAt(1); assertEquals("С буквой", ((TextView) letters.findViewById(R.id.pack_name)).getText().toString()); assertEquals("С точками", ((TextView) dots.findViewById(R.id.pack_name)).getText().toString()); assertTrue("as it was before", letters.isSelected()); assertFalse(dots.isSelected());
        for (int i = 0; i < 3; i++) { CarButtonView l = (CarButtonView) ((ViewGroup) letters.findViewById(R.id.pack_icons)).getChildAt(i), d = (CarButtonView) ((ViewGroup) dots.findViewById(R.id.pack_icons)).getChildAt(i); assertEquals("ЛКС".substring(i, i + 1), l.letter()); assertEquals(-1, l.level()); assertNull(d.letter()); assertEquals(i + 1, d.level()); }
        dots.performClick(); w.v.settle(); assertTrue(dots.isSelected()); assertFalse(letters.isSelected()); bar(null, 1); look(FloatTest.handle(t).widget(), null, 1); ModeBarTest.tab(a, 8); MenuEditor e = (MenuEditor) ((ViewGroup) a.findViewById(R.id.float_editor)).getChildAt(0); look(e.items().get(0), null, 2);
        String[] car = {"0", "1", "2"}; int[] lit = {2, 3, 1}; for (int i = 0; i < 3; i++) { w.push(V217Test.STEER, car[i]); FloatTest.open(t); bar(null, lit[i]); look(f.stone(0), null, lit[i]); look(FloatTest.handle(t).widget(), null, lit[i]); FloatTest.menu(t).draw(new android.graphics.Canvas()); FloatTest.handle(t).draw(new android.graphics.Canvas()); t.s.floatMenu().close(); }
        assertEquals("Усилие руля: Лёгкий", String.valueOf(w.cell(b, 0).getContentDescription())); w.v.sets(); w.tap(b); assertEquals("a tap does what it did", V227Test.one(V217Test.STEER + "=0"), w.v.sets()); bar(null, 2); w.push(V217Test.STEER, "-1"); bar(null, 0); look(FloatTest.handle(t).widget(), null, 0);
        String json = SettingsFile.toJson(a, p()); SettingsFile.resetAll(a, p()); assertFalse(Prefs.flag(p(), Prefs.STEER_DOTS)); SettingsFile.fromJson(p(), json); assertTrue("kept in the file", Prefs.flag(p(), Prefs.STEER_DOTS)); MainActivity again = V210Test.open(); assertTrue(((ViewGroup) again.findViewById(R.id.steer_looks)).getChildAt(1).isSelected());
        ((ViewGroup) again.findViewById(R.id.steer_looks)).getChildAt(0).performClick(); w.push(V217Test.STEER, "1"); bar("С", -1); look(FloatTest.handle(t).widget(), "С", -1);
    }
}
