package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.preference.PreferenceManager;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.InstrumentationRegistry;
import com.bluetooth.communicator.Message;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import nie.translator.rtranslatordevedition.R;
import nie.translator.rtranslatordevedition.tools.gui.messages.GuiMessage;
import nie.translator.rtranslatordevedition.tools.gui.messages.MessagesAdapter;
import nie.translator.rtranslatordevedition.voice_translation._conversation_mode._conversation.main.ConversationMainFragment;
import nie.translator.rtranslatordevedition.voice_translation._walkie_talkie_mode._walkie_talkie.WalkieTalkieFragment;
import org.junit.Test;

/** Production Fragment/view smoke for callback-before-snapshot and callback-after-teardown. */
public class VoiceUiSnapshotInstrumentedTest {
    @Test public void conversationViewBuffersEarlyMessageAndRejectsOldCallbacks() throws Exception {
        exercise(new ConversationMainFragment());
    }

    @Test public void walkieViewBuffersEarlyMessageAndRejectsOldCallbacks() throws Exception {
        exercise(new WalkieTalkieFragment());
    }

    @Test public void cancelledAttributesAndDisconnectedCommunicatorIgnoreQueuedReply() {
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        final AtomicInteger delivered = new AtomicInteger();
        instrumentation.runOnMainSync(new Runnable() {
            @Override public void run() {
                nie.translator.rtranslatordevedition.voice_translation._walkie_talkie_mode
                        ._walkie_talkie.WalkieTalkieService.WalkieTalkieServiceCommunicator communicator =
                        new nie.translator.rtranslatordevedition.voice_translation
                                ._walkie_talkie_mode._walkie_talkie.WalkieTalkieService
                                .WalkieTalkieServiceCommunicator(99);
                VoiceTranslationService.AttributesListener listener =
                        new VoiceTranslationService.AttributesListener() {
                            @Override public void onSuccess(ArrayList<GuiMessage> messages,
                                    long revision, boolean messagesTruncated,
                                    boolean micMute, boolean audioMute,
                                    boolean editOpen, boolean headset) {
                                delivered.incrementAndGet();
                            }
                        };
                VoiceTranslationService.AttributesRequest request = communicator.getAttributes(listener);
                request.cancel();
                Bundle reply = new Bundle();
                reply.putInt("requestId", 1);
                reply.putParcelableArrayList("messages", new ArrayList<GuiMessage>());
                communicator.executeCallback(VoiceTranslationService.ON_ATTRIBUTES, reply);
                assertEquals(0, delivered.get());

                communicator.getAttributes(listener);
                communicator.stopCommunication();
                reply.putInt("requestId", 2);
                communicator.executeCallback(VoiceTranslationService.ON_ATTRIBUTES, reply);
                assertEquals(0, delivered.get());
            }
        });
    }

    private void exercise(final VoiceTranslationFragment fragment) throws Exception {
        final Context context = InstrumentationRegistry.getTargetContext();
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT).commit();
        final VoiceTranslationActivity activity = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context, VoiceTranslationActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        final AtomicReference<VoiceTranslationFragment.VoiceTranslationServiceCallback> oldCallback =
                new AtomicReference<>();
        final AtomicReference<VoiceMessageSnapshotGate<GuiMessage>> oldGate =
                new AtomicReference<>();
        try {
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() {
                    Bundle delayConnect = new Bundle();
                    delayConnect.putBoolean("firstStart", true);
                    fragment.setArguments(delayConnect);
                    activity.getSupportFragmentManager().beginTransaction()
                            .replace(R.id.fragment_container, fragment).commitNow();
                    RecyclerView list = fragment.requireView().findViewById(R.id.recycler_view);
                    assertNotNull("adapter must exist before service attributes", list.getAdapter());
                    assertEquals(0, list.getAdapter().getItemCount());

                    long generation = fragment.beginVoiceConnectionGeneration();
                    VoiceTranslationFragment.VoiceTranslationServiceCallback callback =
                            fragment.new VoiceTranslationServiceCallback(generation);
                    VoiceMessageSnapshotGate<GuiMessage> gate = gate(fragment);
                    oldCallback.set(callback);
                    oldGate.set(gate);
                    callback.onMessage(message(activity, "partial", false), 2L);
                    assertEquals(0, list.getAdapter().getItemCount());
                    gate.onSnapshot(1L, Collections.singletonList(message(activity, "history")));
                    assertEquals(2, list.getAdapter().getItemCount());
                    callback.onMessage(message(activity, "final"), 3L);
                    assertEquals(2, list.getAdapter().getItemCount());
                    assertEquals(true, ((MessagesAdapter) list.getAdapter()).getMessage(1).isFinal());

                    long reconnectGeneration = fragment.beginVoiceConnectionGeneration();
                    VoiceTranslationFragment.VoiceTranslationServiceCallback reconnectCallback =
                            fragment.new VoiceTranslationServiceCallback(reconnectGeneration);
                    callback.onMessage(message(activity, "old connection"), 4L);
                    assertEquals(2, list.getAdapter().getItemCount());
                    VoiceMessageSnapshotGate<GuiMessage> reconnectGate = gate(fragment);
                    reconnectGate.onSnapshot(3L, Collections.singletonList(
                            message(activity, "reconnected history")));
                    reconnectCallback.onMessage(message(activity, "current connection"), 4L);
                    assertEquals(2, list.getAdapter().getItemCount());
                    assertEquals("current connection", ((MessagesAdapter) list.getAdapter())
                            .getMessage(1).getMessage().getText());

                    activity.getSupportFragmentManager().beginTransaction()
                            .replace(R.id.fragment_container, new Fragment()).commitNow();
                    assertNull(fragment.getView());
                    callback.onMessage(message(activity, "late"), 4L);
                    callback.onVoiceStarted();
                    callback.onVoiceEnded();
                    gate.onSnapshot(4L, Collections.singletonList(message(activity, "stale")));
                    assertNull(fragment.getView());

                    VoiceTranslationFragment successor = fragment instanceof ConversationMainFragment
                            ? new ConversationMainFragment() : new WalkieTalkieFragment();
                    Bundle nextDelay = new Bundle();
                    nextDelay.putBoolean("firstStart", true);
                    successor.setArguments(nextDelay);
                    activity.getSupportFragmentManager().beginTransaction()
                            .replace(R.id.fragment_container, successor).commitNow();
                    RecyclerView nextList = successor.requireView().findViewById(R.id.recycler_view);
                    assertNotNull(nextList.getAdapter());
                    callback.onMessage(message(activity, "old generation"), 5L);
                    assertEquals(0, nextList.getAdapter().getItemCount());
                }
            });
            instrumentation.waitForIdleSync();
            assertNotNull(oldCallback.get());
            assertNotNull(oldGate.get());
        } finally {
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { activity.finish(); }
            });
            instrumentation.waitForIdleSync();
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                            VoiceTranslationActivity.PAIRING_FRAGMENT).commit();
        }
    }

    private static GuiMessage message(Context context, String text) {
        return message(context, text, true);
    }

    private static GuiMessage message(Context context, String text, boolean isFinal) {
        return new GuiMessage(new Message(context, text), true, isFinal);
    }

    @SuppressWarnings("unchecked")
    private static VoiceMessageSnapshotGate<GuiMessage> gate(VoiceTranslationFragment fragment) {
        try {
            Field field = VoiceTranslationFragment.class.getDeclaredField("messageGate");
            field.setAccessible(true);
            return (VoiceMessageSnapshotGate<GuiMessage>) field.get(fragment);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
