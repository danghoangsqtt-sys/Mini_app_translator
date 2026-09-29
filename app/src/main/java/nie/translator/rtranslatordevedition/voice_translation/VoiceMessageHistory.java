package nie.translator.rtranslatordevedition.voice_translation;

import android.os.Bundle;
import android.os.Parcel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import nie.translator.rtranslatordevedition.tools.gui.messages.GuiMessage;

/** Bounded final-message retention and measured Messenger snapshot construction. */
final class VoiceMessageHistory {
    static final int MAX_FINAL_MESSAGES = 200;
    static final long MAX_TEXT_BYTES = 256L * 1024L;
    static final int MAX_ATTRIBUTES_PARCEL_BYTES = 128 * 1024;

    private static final class Entry {
        final GuiMessage message;
        final int textBytes;
        Entry(GuiMessage message, int textBytes) {
            this.message = message;
            this.textBytes = textBytes;
        }
    }

    private final ArrayDeque<Entry> finals = new ArrayDeque<>();
    private long retainedTextBytes;
    private boolean truncated;

    synchronized void retain(GuiMessage message) {
        if (message == null || !message.isFinal() || message.getMessage() == null) { return; }
        int bytes = message.getMessage().getData() == null
                ? -1 : message.getMessage().getData().length;
        if (bytes < 0 || bytes > MAX_TEXT_BYTES) {
            truncated = true;
            return;
        }
        GuiMessage copy = new GuiMessage(message.getMessage().copyForQueue(),
                message.isMine(), true);
        while (!finals.isEmpty() && (finals.size() >= MAX_FINAL_MESSAGES
                || bytes > MAX_TEXT_BYTES - retainedTextBytes)) {
            Entry removed = finals.removeFirst();
            retainedTextBytes -= removed.textBytes;
            truncated = true;
        }
        finals.addLast(new Entry(copy, bytes));
        retainedTextBytes += bytes;
    }

    synchronized void writeSnapshotTo(Bundle attributes) {
        ArrayList<GuiMessage> recent = new ArrayList<>(finals.size());
        for (Entry entry : finals) {
            recent.add(entry.message);
        }
        boolean clipped = truncated;
        while (true) {
            attributes.putParcelableArrayList("messages", recent);
            attributes.putBoolean("messagesTruncated", clipped);
            if (parcelBytes(attributes) <= MAX_ATTRIBUTES_PARCEL_BYTES) { return; }
            if (recent.isEmpty()) {
                throw new IllegalStateException("Attributes metadata exceeds parcel budget");
            }
            recent.remove(0);
            clipped = true;
        }
    }

    private static int parcelBytes(Bundle value) {
        Parcel parcel = Parcel.obtain();
        try {
            value.writeToParcel(parcel, 0);
            return parcel.dataSize();
        } finally {
            parcel.recycle();
        }
    }

    synchronized int size() { return finals.size(); }
    synchronized long retainedTextBytes() { return retainedTextBytes; }
    synchronized void clear() {
        finals.clear();
        retainedTextBytes = 0L;
        truncated = false;
    }
}
