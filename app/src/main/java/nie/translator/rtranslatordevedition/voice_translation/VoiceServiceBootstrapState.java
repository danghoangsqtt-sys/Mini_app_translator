package nie.translator.rtranslatordevedition.voice_translation;

/** Thread-safe lifecycle gate for one foreground voice-service instance. */
final class VoiceServiceBootstrapState {
    enum State {
        NEW,
        PROMOTED,
        INITIALIZING,
        READY,
        STOPPING,
        CLOSED
    }

    private State state = State.NEW;

    synchronized State get() {
        return state;
    }

    synchronized boolean markPromoted() {
        if (state == State.NEW) {
            state = State.PROMOTED;
            return true;
        }
        return state == State.PROMOTED || state == State.INITIALIZING || state == State.READY;
    }

    synchronized boolean beginInitialization() {
        if (state != State.PROMOTED) {
            return false;
        }
        state = State.INITIALIZING;
        return true;
    }

    synchronized boolean markReady() {
        if (state != State.INITIALIZING) {
            return false;
        }
        state = State.READY;
        return true;
    }

    synchronized boolean isReady() {
        return state == State.READY;
    }

    synchronized boolean beginStopping() {
        if (state == State.STOPPING || state == State.CLOSED) {
            return false;
        }
        state = State.STOPPING;
        return true;
    }

    synchronized void markClosed() {
        state = State.CLOSED;
    }

    synchronized boolean isStoppingOrClosed() {
        return state == State.STOPPING || state == State.CLOSED;
    }
}
