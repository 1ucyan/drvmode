package com.haval.modebar;
import static org.junit.Assert.*;
import android.app.AlertDialog; import android.provider.Settings; import android.view.View; import android.widget.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
/** "Отладка": the button writes adb_wifi_enabled and the section says what came of it. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 28, qualifiers = "ru-w1920dp-h1080dp-land-mdpi", shadows = ModeBarTest.Services.class) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class DebugTest {
    ModeBarTest t = new ModeBarTest();
    @Before public void up() { t.up(); }
    @After public void down() { t.down(); }
    static String key(MainActivity a) { return Settings.Global.getString(a.getContentResolver(), "adb_wifi_enabled"); }
    static MainActivity open() { MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); for (int i = 0; i < 6; i++) a.findViewById(R.id.logo).performClick(); assertFalse("six are not enough", ModeBarTest.shownTab(a, R.string.tab_debug)); a.findViewById(R.id.logo).performClick(); assertTrue(ModeBarTest.shownTab(a, R.string.tab_debug)); return a; }
    static String state(MainActivity a) { return ((TextView) a.findViewById(R.id.debug_state)).getText().toString(); }
    @Test public void writesOnlyWhenPressed() {
        ModeBarTest.allow(); MainActivity a = open(); assertEquals(View.VISIBLE, a.findViewById(R.id.page_debug).getVisibility()); Button b = a.findViewById(R.id.debug_enable); assertEquals("Включить отладку", b.getText().toString()); assertNull("nothing by itself", key(a)); assertEquals("adb_wifi_enabled: не задано\nОтладка (adb): выключена\nПорт отладки по сети: закрыт", state(a));
        b.performClick(); assertEquals("1", key(a)); assertEquals("Записано: adb_wifi_enabled = 1", ShadowToast.getTextOfLatestToast()); assertEquals("written, but the port is what counts", "adb_wifi_enabled: 1\nОтладка (adb): выключена\nПорт отладки по сети: закрыт", state(a));
        Settings.Global.putInt(a.getContentResolver(), "adb_enabled", 1); ShadowSystemProperties.override("service.adb.tcp.port", "5555"); ModeBarTest.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); assertEquals("adb_wifi_enabled: 1\nОтладка (adb): включена\nПорт отладки по сети: 5555", state(a));
    }
    @Test public void asksForTheRightFirst() {
        MainActivity a = open(); a.findViewById(R.id.debug_enable).performClick(); assertNull(key(a)); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog(); assertTrue(d.isShowing()); assertEquals("Дать право", d.getButton(-1).getText().toString()); d.dismiss(); assertNull(key(a));
    }
}
