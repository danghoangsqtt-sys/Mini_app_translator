package com.bluetooth.communicator;

import java.nio.charset.StandardCharsets;
import nie.translator.rtranslatordevedition.tools.collections.BoundedByteQueue;

/** Admission policy for the two outbound Bluetooth channels; no transport framing changes. */
final class OutboundMessageQueue {
    enum Admission { ACCEPTED, FULL, TOO_LARGE, INVALID, CLOSED, DISCONNECTED }

    private static final int MAX_TEXT_COUNT = 32;
    private static final long MAX_TEXT_BYTES = 256L * 1024L;
    private static final int MAX_NORMAL_TEXT_COUNT = 28;
    private static final long MAX_NORMAL_TEXT_BYTES = 252L * 1024L;
    private static final int MAX_DATA_COUNT = 4;
    private static final long MAX_DATA_BYTES = 1024L * 1024L;

    private final boolean textChannel;
    private final BoundedByteQueue<Message> messages;

    private OutboundMessageQueue(boolean textChannel) {
        this.textChannel = textChannel;
        messages = textChannel
                ? new BoundedByteQueue<>(MAX_TEXT_COUNT, MAX_TEXT_BYTES)
                : new BoundedByteQueue<>(MAX_DATA_COUNT, MAX_DATA_BYTES);
    }

    static OutboundMessageQueue text() { return new OutboundMessageQueue(true); }
    static OutboundMessageQueue data() { return new OutboundMessageQueue(false); }

    synchronized Admission offer(Message message) {
        if (messages.isClosed()) { return Admission.CLOSED; }
        if (message == null || message.dataLength() < 0 || message.getHeader() == null
                || message.getHeader().getBytes(StandardCharsets.UTF_8).length != 1) {
            return Admission.INVALID;
        }
        int bytes = message.dataLength();
        if (bytes > (textChannel ? Channel.MAX_TEXT_BYTES : Channel.MAX_DATA_BYTES)) {
            return Admission.TOO_LARGE;
        }
        boolean ordinaryText = textChannel && "m".equals(message.getHeader());
        if (ordinaryText && (messages.size() >= MAX_NORMAL_TEXT_COUNT
                || bytes > MAX_NORMAL_TEXT_BYTES - messages.retainedBytes())) {
            return Admission.FULL;
        }
        Message copy = message.copyForQueue();
        return messages.offer(copy, copy.dataLength()) ? Admission.ACCEPTED : Admission.FULL;
    }

    synchronized Message peek() { return messages.peek(); }
    synchronized Message poll() { return messages.poll(); }
    synchronized int size() { return messages.size(); }
    synchronized long retainedBytes() { return messages.retainedBytes(); }
    synchronized void clear() { messages.clear(); }
    synchronized void close() { messages.close(); }
}
