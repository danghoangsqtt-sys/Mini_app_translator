package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.Parcel;
import androidx.test.InstrumentationRegistry;
import com.bluetooth.communicator.Message;
import java.util.ArrayList;
import nie.translator.rtranslatordevedition.tools.gui.messages.GuiMessage;
import org.junit.Test;

public class VoiceMessageHistoryInstrumentedTest {
    @Test public void tenThousandFinalsAndRepeatedRestoresStayUnderBothBudgets() {
        Context context = InstrumentationRegistry.getTargetContext();
        VoiceMessageHistory history = new VoiceMessageHistory();
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 600; index++) { text.append('\u20ac'); }
        for (int index = 0; index < 10_000; index++) {
            history.retain(new GuiMessage(new Message(context, text.toString() + index), true, true));
            assertTrue(history.size() <= VoiceMessageHistory.MAX_FINAL_MESSAGES);
            assertTrue(history.retainedTextBytes() <= VoiceMessageHistory.MAX_TEXT_BYTES);
        }
        for (int index = 0; index < 20; index++) {
            Bundle attributes = attributes(index);
            history.writeSnapshotTo(attributes);
            assertTrue(attributes.getBoolean("messagesTruncated"));
            assertSnapshotFitsAndRoundTrips(attributes);
        }
        history.clear();
        assertEquals(0, history.size());
        assertEquals(0L, history.retainedTextBytes());
    }

    @Test public void singleNearLimitMessageIsOmittedFromParcelWithTruncationSignal() {
        Context context = InstrumentationRegistry.getTargetContext();
        VoiceMessageHistory history = new VoiceMessageHistory();
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 240_000; index++) { text.append('x'); }
        history.retain(new GuiMessage(new Message(context, text.toString()), true, true));
        Bundle attributes = attributes(1);
        history.writeSnapshotTo(attributes);
        assertEquals(1, history.size());
        assertTrue(attributes.getBoolean("messagesTruncated"));
        assertTrue(attributes.<GuiMessage>getParcelableArrayList("messages").isEmpty());
        assertSnapshotFitsAndRoundTrips(attributes);
        history.retain(new GuiMessage(new Message(context, "partial"), true, false));
        assertEquals(1, history.size());
    }

    private static Bundle attributes(int requestId) {
        Bundle bundle = new Bundle();
        bundle.putInt("callback", VoiceTranslationService.ON_ATTRIBUTES);
        bundle.putInt("requestId", requestId);
        bundle.putLong("messageRevision", 10_000L);
        bundle.putBoolean("isMicMute", true);
        bundle.putBoolean("isAudioMute", true);
        bundle.putBoolean("isEditTextOpen", false);
        bundle.putBoolean("isBluetoothHeadsetConnected", false);
        return bundle;
    }

    private static void assertSnapshotFitsAndRoundTrips(Bundle attributes) {
        Parcel parcel = Parcel.obtain();
        try {
            attributes.writeToParcel(parcel, 0);
            assertTrue(parcel.dataSize() <= VoiceMessageHistory.MAX_ATTRIBUTES_PARCEL_BYTES);
            parcel.setDataPosition(0);
            Bundle copy = Bundle.CREATOR.createFromParcel(parcel);
            copy.setClassLoader(GuiMessage.class.getClassLoader());
            ArrayList<GuiMessage> messages = copy.getParcelableArrayList("messages");
            assertTrue(messages.size() <= VoiceMessageHistory.MAX_FINAL_MESSAGES);
            assertFalse(messages.contains(null));
        } finally {
            parcel.recycle();
        }
    }
}
