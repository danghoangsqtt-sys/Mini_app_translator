package com.bluetooth.communicator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OutboundMessageQueueTest {
    @Test public void stalledTextReservesFourControlSlotsAndCopiesPayload() {
        OutboundMessageQueue queue = OutboundMessageQueue.text();
        byte[] source = new byte[100];
        source[0] = 7;
        Message text = new Message(null, "m", source);
        for (int index = 0; index < 10_000; index++) {
            assertEquals(index < 28 ? OutboundMessageQueue.Admission.ACCEPTED
                    : OutboundMessageQueue.Admission.FULL, queue.offer(text));
            assertTrue(queue.size() <= 32);
            assertTrue(queue.retainedBytes() <= 256L * 1024L);
        }
        source[0] = 9;
        assertEquals(7, queue.peek().getData()[0]);
        Message control = new Message(null, "d", new byte[100]);
        for (int index = 0; index < 4; index++) {
            assertEquals(OutboundMessageQueue.Admission.ACCEPTED, queue.offer(control));
        }
        assertEquals(OutboundMessageQueue.Admission.FULL, queue.offer(control));
        assertEquals(32, queue.size());
        for (int index = 0; index < 28; index++) {
            assertEquals("m", queue.poll().getHeader());
        }
        for (int index = 0; index < 4; index++) {
            assertEquals("d", queue.poll().getHeader());
        }
        assertEquals(0L, queue.retainedBytes());
    }

    @Test public void stalledDataHasFourItemMegabyteBudgetAndCloseRejects() {
        OutboundMessageQueue queue = OutboundMessageQueue.data();
        Message data = new Message(null, "i", new byte[256 * 1024]);
        for (int index = 0; index < 10_000; index++) {
            assertEquals(index < 4 ? OutboundMessageQueue.Admission.ACCEPTED
                    : OutboundMessageQueue.Admission.FULL, queue.offer(data));
            assertTrue(queue.size() <= 4);
            assertTrue(queue.retainedBytes() <= 1024L * 1024L);
        }
        assertEquals(OutboundMessageQueue.Admission.TOO_LARGE,
                queue.offer(new Message(null, "i", new byte[256 * 1024 + 1])));
        queue.close();
        assertEquals(0L, queue.retainedBytes());
        assertEquals(OutboundMessageQueue.Admission.CLOSED, queue.offer(data));
    }

    @Test public void invalidHeaderAndNullPayloadDoNotEnterQueue() {
        OutboundMessageQueue queue = OutboundMessageQueue.text();
        assertEquals(OutboundMessageQueue.Admission.INVALID,
                queue.offer(new Message(null, new byte[1])));
        assertEquals(OutboundMessageQueue.Admission.INVALID, queue.offer(null));
        assertFalse(queue.size() > 0);
    }
}
