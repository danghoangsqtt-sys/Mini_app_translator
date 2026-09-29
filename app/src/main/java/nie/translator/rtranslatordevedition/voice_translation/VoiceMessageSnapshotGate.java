package nie.translator.rtranslatordevedition.voice_translation;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Orders one connection's message snapshot and live callbacks without retaining a view. */
final class VoiceMessageSnapshotGate<T> {
    interface Sink<T> {
        void onSnapshot(List<T> messages);
        void onEvent(T message);
    }

    private static final int MAX_PENDING_EVENTS = 256;
    private final Sink<T> sink;
    private final TreeMap<Long, T> pending = new TreeMap<>();
    private long appliedRevision;
    private boolean snapshotReady;
    private boolean resyncRequested;
    private boolean closed;

    VoiceMessageSnapshotGate(Sink<T> sink) {
        this.sink = sink;
    }

    /** Returns true once when a fresh snapshot is required after a burst or revision gap. */
    boolean onEvent(long revision, T message) {
        if (closed || revision <= 0 || message == null
                || (snapshotReady && revision <= appliedRevision)) {
            return false;
        }
        pending.put(revision, message);
        if (pending.size() > MAX_PENDING_EVENTS) {
            pending.clear();
            snapshotReady = false;
            if (!resyncRequested) {
                resyncRequested = true;
                return true;
            }
            return false;
        }
        drain();
        return false;
    }

    void onSnapshot(long revision, List<T> messages) {
        if (closed || revision < 0 || (snapshotReady && revision < appliedRevision)) {
            return;
        }
        appliedRevision = revision;
        snapshotReady = true;
        resyncRequested = false;
        sink.onSnapshot(messages == null ? new ArrayList<T>() : new ArrayList<>(messages));
        pending.headMap(revision, true).clear();
        drain();
    }

    void close() {
        closed = true;
        pending.clear();
    }

    private void drain() {
        if (!snapshotReady || closed) {
            return;
        }
        while (pending.containsKey(appliedRevision + 1)) {
            T message = pending.remove(++appliedRevision);
            sink.onEvent(message);
        }
    }
}
