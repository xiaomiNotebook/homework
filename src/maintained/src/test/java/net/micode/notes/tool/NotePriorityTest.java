package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** M02 三级优先级存储值及非法数据归一化测试。 */
public class NotePriorityTest {

    @Test
    public void supportedPrioritiesKeepTheirStorageValues() {
        assertEquals(0, NotePriority.LOW);
        assertEquals(1, NotePriority.MEDIUM);
        assertEquals(2, NotePriority.HIGH);
        assertEquals(NotePriority.LOW, NotePriority.normalize(NotePriority.LOW));
        assertEquals(NotePriority.MEDIUM, NotePriority.normalize(NotePriority.MEDIUM));
        assertEquals(NotePriority.HIGH, NotePriority.normalize(NotePriority.HIGH));
    }

    @Test
    public void unknownPrioritiesFallBackToMedium() {
        assertEquals(NotePriority.MEDIUM, NotePriority.normalize(-1));
        assertEquals(NotePriority.MEDIUM, NotePriority.normalize(3));
        assertEquals(NotePriority.MEDIUM, NotePriority.normalize(Integer.MAX_VALUE));
    }
}
