package nie.translator.rtranslatordevedition.tools.collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BoundedByteQueueTest {
    @Test public void tenThousandOffersNeverExceedCountOrBytesAndKeepAcceptedFifo() {
        BoundedByteQueue<Integer> queue = new BoundedByteQueue<>(16, 256);
        for (int index = 0; index < 10_000; index++) {
            assertEquals(index < 16, queue.offer(index, 16));
            assertTrue(queue.size() <= 16);
            assertTrue(queue.retainedBytes() <= 256);
        }
        for (int index = 0; index < 16; index++) {
            assertEquals(Integer.valueOf(index), queue.poll());
        }
        assertNull(queue.poll());
        assertEquals(0L, queue.retainedBytes());
    }

    @Test public void rejectsNegativeAndOverflowedCostsWithoutChangingCounters() {
        BoundedByteQueue<String> queue = new BoundedByteQueue<>(2, Long.MAX_VALUE);
        assertFalse(queue.offer("negative", -1L));
        assertTrue(queue.offer("first", Long.MAX_VALUE - 1L));
        assertFalse(queue.offer("overflow", Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE - 1L, queue.retainedBytes());
        assertEquals("first", queue.poll());
        assertEquals(0L, queue.retainedBytes());
    }

    @Test public void clearAndCloseReleaseBytesAndRejectLateWork() {
        BoundedByteQueue<String> queue = new BoundedByteQueue<>(4, 100);
        assertTrue(queue.offer("first", 60));
        queue.clear();
        assertEquals(0L, queue.retainedBytes());
        assertTrue(queue.offer("second", 80));
        queue.close();
        assertEquals(0L, queue.retainedBytes());
        assertEquals(0, queue.size());
        assertFalse(queue.offer("late", 1));
    }
}
