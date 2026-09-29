package nie.translator.rtranslatordevedition.voice_translation;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VoiceServicePermissionStateTest {
    @Test
    public void grantedPermissionProceedsWithoutCreatingPendingState() {
        VoiceServicePermissionState state = new VoiceServicePermissionState();
        VoiceServicePermissionState.Decision decision = state.request(
                VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT, true);

        assertEquals(VoiceServicePermissionState.Action.PROCEED, decision.action);
        assertEquals(VoiceServicePermissionState.MODE_NONE, state.getPendingMode());
    }

    @Test
    public void recreatedPendingRequestCompletesAndConsumesGrantExactlyOnce() {
        VoiceServicePermissionState original = new VoiceServicePermissionState();
        VoiceServicePermissionState.Decision launch = original.request(
                VoiceTranslationActivity.CONVERSATION_FRAGMENT, false);
        assertEquals(VoiceServicePermissionState.Action.LAUNCH, launch.action);

        VoiceServicePermissionState restored = new VoiceServicePermissionState(
                original.getNextToken(), original.getPendingMode(), original.getPendingToken(),
                original.getGrantedMode(), original.getGrantedToken());
        assertEquals(VoiceServicePermissionState.Action.WAIT,
                restored.request(VoiceTranslationActivity.CONVERSATION_FRAGMENT, true).action);

        VoiceServicePermissionState.Result result = restored.complete(true);
        assertEquals(VoiceTranslationActivity.CONVERSATION_FRAGMENT, result.mode);
        assertEquals(launch.token, result.token);
        assertTrue(restored.consumeGranted(result.mode, result.token));
        assertFalse(restored.consumeGranted(result.mode, result.token));
        assertNull(restored.complete(true));
    }

    @Test
    public void denialAndModeChangeClearContinuation() {
        VoiceServicePermissionState state = new VoiceServicePermissionState();
        state.request(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT, false);
        VoiceServicePermissionState.Result denied = state.complete(false);
        assertFalse(denied.granted);
        assertEquals(VoiceServicePermissionState.MODE_NONE, state.getPendingMode());
        assertEquals(VoiceServicePermissionState.MODE_NONE, state.getGrantedMode());

        state.request(VoiceTranslationActivity.CONVERSATION_FRAGMENT, false);
        state.retainOnlyMode(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT);
        assertEquals(VoiceServicePermissionState.MODE_NONE, state.getPendingMode());
        assertNull(state.complete(true));
    }

    @Test(expected = IllegalArgumentException.class)
    public void pairingCannotOwnVoicePermissionRequest() {
        new VoiceServicePermissionState().request(VoiceTranslationActivity.PAIRING_FRAGMENT, false);
    }
}
