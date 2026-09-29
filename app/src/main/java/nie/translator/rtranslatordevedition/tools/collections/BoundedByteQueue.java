package nie.translator.rtranslatordevedition.tools.collections;

import java.util.ArrayDeque;

/** A FIFO admission gate. Callers must pass immutable values or copy mutable payloads first. */
public final class BoundedByteQueue<T> {
    private static final class Entry<T> {
        final T value;
        final long bytes;
        Entry(T value, long bytes) { this.value = value; this.bytes = bytes; }
    }

    private final int maxCount;
    private final long maxBytes;
    private final ArrayDeque<Entry<T>> values = new ArrayDeque<>();
    private long retainedBytes;
    private boolean closed;

    public BoundedByteQueue(int maxCount, long maxBytes) {
        if (maxCount <= 0 || maxBytes <= 0L) {
            throw new IllegalArgumentException("Queue limits must be positive");
        }
        this.maxCount = maxCount;
        this.maxBytes = maxBytes;
    }

    public synchronized boolean offer(T value, long bytes) {
        if (closed || value == null || bytes < 0L || bytes > maxBytes - retainedBytes
                || values.size() >= maxCount) {
            return false;
        }
        values.addLast(new Entry<>(value, bytes));
        retainedBytes += bytes;
        return true;
    }

    public synchronized T peek() {
        Entry<T> entry = values.peekFirst();
        return entry == null ? null : entry.value;
    }

    public synchronized T poll() {
        Entry<T> entry = values.pollFirst();
        if (entry == null) { return null; }
        retainedBytes -= entry.bytes;
        return entry.value;
    }

    public synchronized void clear() {
        values.clear();
        retainedBytes = 0L;
    }

    public synchronized void close() {
        closed = true;
        clear();
    }

    public synchronized int size() { return values.size(); }
    public synchronized long retainedBytes() { return retainedBytes; }
    public synchronized boolean isClosed() { return closed; }
}
