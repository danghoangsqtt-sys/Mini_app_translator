package nie.translator.rtranslatordevedition.voice_translation;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoiceServiceBootstrapStateTest {
    @Test
    public void happyPathRequiresPromotionBeforeInitialization() {
        VoiceServiceBootstrapState state = new VoiceServiceBootstrapState();

        assertEquals(VoiceServiceBootstrapState.State.NEW, state.get());
        assertFalse(state.beginInitialization());
        assertTrue(state.markPromoted());
        assertTrue(state.beginInitialization());
        assertTrue(state.markReady());
        assertTrue(state.isReady());
        assertTrue(state.beginStopping());
        state.markClosed();
        assertEquals(VoiceServiceBootstrapState.State.CLOSED, state.get());
    }

    @Test
    public void duplicateAndLateTransitionsCannotReopenClosedService() {
        VoiceServiceBootstrapState state = new VoiceServiceBootstrapState();
        assertTrue(state.markPromoted());
        assertTrue(state.markPromoted());
        assertTrue(state.beginInitialization());
        assertFalse(state.beginInitialization());
        assertTrue(state.markReady());
        assertFalse(state.markReady());
        assertTrue(state.beginStopping());
        assertFalse(state.beginStopping());
        state.markClosed();

        assertFalse(state.markPromoted());
        assertFalse(state.beginInitialization());
        assertFalse(state.isReady());
        assertTrue(state.isStoppingOrClosed());
    }

    @Test
    public void partialInitializationCanAlwaysStop() {
        VoiceServiceBootstrapState state = new VoiceServiceBootstrapState();
        assertTrue(state.markPromoted());
        assertTrue(state.beginInitialization());
        assertTrue(state.beginStopping());
        state.markClosed();
        assertEquals(VoiceServiceBootstrapState.State.CLOSED, state.get());
    }
}
