package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class VoiceMessageSnapshotGateTest {
    @Test
    public void eventBeforeSnapshotReplaysOnlyWhenNewerThanSnapshot() {
        RecordingSink sink = new RecordingSink();
        VoiceMessageSnapshotGate<String> gate = new VoiceMessageSnapshotGate<>(sink);
        gate.onEvent(2, "second");
        gate.onEvent(1, "first");
        assertTrue(sink.calls.isEmpty());
        gate.onSnapshot(1, Collections.singletonList("first"));
        assertEquals(Arrays.asList("snapshot:first", "event:second"), sink.calls);
        gate.onEvent(2, "duplicate");
        assertEquals(2, sink.calls.size());
    }

    @Test
    public void outOfOrderEventsWaitForMissingRevision() {
        RecordingSink sink = new RecordingSink();
        VoiceMessageSnapshotGate<String> gate = new VoiceMessageSnapshotGate<>(sink);
        gate.onSnapshot(2, Collections.<String>emptyList());
        gate.onEvent(4, "four");
        assertEquals(1, sink.calls.size());
        gate.onEvent(3, "three");
        assertEquals(Arrays.asList("snapshot:", "event:three", "event:four"), sink.calls);
    }

    @Test
    public void oldSnapshotAndClosedGenerationCannotRender() {
        RecordingSink sink = new RecordingSink();
        VoiceMessageSnapshotGate<String> gate = new VoiceMessageSnapshotGate<>(sink);
        gate.onSnapshot(5, Collections.singletonList("current"));
        gate.onSnapshot(4, Collections.singletonList("stale"));
        gate.close();
        gate.onEvent(6, "late");
        gate.onSnapshot(7, Collections.singletonList("late"));
        assertEquals(Collections.singletonList("snapshot:current"), sink.calls);
    }

    @Test
    public void pendingBurstRequestsOneResyncAndRemainsBounded() {
        RecordingSink sink = new RecordingSink();
        VoiceMessageSnapshotGate<String> gate = new VoiceMessageSnapshotGate<>(sink);
        int refreshes = 0;
        for (int revision = 1; revision <= 1000; revision++) {
            if (gate.onEvent(revision, "item")) {
                refreshes++;
            }
        }
        assertEquals(1, refreshes);
        assertTrue(sink.calls.isEmpty());
        gate.onSnapshot(1000, Collections.singletonList("latest"));
        assertEquals(Collections.singletonList("snapshot:latest"), sink.calls);
        assertFalse(gate.onEvent(1001, "next"));
        assertEquals("event:next", sink.calls.get(1));
    }

    private static final class RecordingSink implements VoiceMessageSnapshotGate.Sink<String> {
        final List<String> calls = new ArrayList<>();

        @Override public void onSnapshot(List<String> messages) {
            calls.add("snapshot:" + join(messages));
        }

        @Override public void onEvent(String message) {
            calls.add("event:" + message);
        }

        private String join(List<String> values) {
            StringBuilder result = new StringBuilder();
            for (String value : values) {
                if (result.length() > 0) { result.append(','); }
                result.append(value);
            }
            return result.toString();
        }
    }
}
