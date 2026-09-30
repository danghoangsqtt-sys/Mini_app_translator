package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.preference.PreferenceManager;
import androidx.test.InstrumentationRegistry;
import org.junit.Test;

/** Framework-only fixture so the same test APK can seed a pre-9.13 debug APK. */
public final class QualificationSeedInstrumentedTest {
    private static final String FRAGMENT_KEY = "fragment";

    @Test public void seedConversation() { seed(1); }
    @Test public void seedWalkie() { seed(2); }

    private static void seed(int mode) {
        Context context = InstrumentationRegistry.getTargetContext();
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(FRAGMENT_KEY, mode).commit());
        assertEquals(mode, PreferenceManager.getDefaultSharedPreferences(context)
                .getInt(FRAGMENT_KEY, -1));
    }
}
