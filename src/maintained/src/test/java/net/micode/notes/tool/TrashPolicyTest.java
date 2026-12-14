package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** M01 回收站保留期限与到期边界的 JVM 单元测试。 */
public class TrashPolicyTest {
    private static final long NOW = 1_700_000_000_000L;
    private static final long DAY = TrashPolicy.DAY_IN_MILLIS;

    @Test
    public void parseRetentionDaysAcceptsConfiguredValues() {
        assertEquals(7, TrashPolicy.parseRetentionDays("7"));
        assertEquals(30, TrashPolicy.parseRetentionDays("30"));
        assertEquals(60, TrashPolicy.parseRetentionDays("60"));
        assertEquals(90, TrashPolicy.parseRetentionDays("90"));
    }

    @Test
    public void invalidRetentionFallsBackToThirtyDays() {
        assertEquals(30, TrashPolicy.parseRetentionDays(null));
        assertEquals(30, TrashPolicy.parseRetentionDays(""));
        assertEquals(30, TrashPolicy.parseRetentionDays("invalid"));
        assertEquals(30, TrashPolicy.parseRetentionDays("0"));
        assertEquals(30, TrashPolicy.parseRetentionDays("-7"));
        assertEquals(30, TrashPolicy.normalizeRetentionDays(0));
    }

    @Test
    public void remainingDaysUsesCeilingAndClampsAtZero() {
        long deletedDate = NOW - 10 * DAY;
        assertEquals(30, TrashPolicy.getRemainingDays(deletedDate, deletedDate, 30));
        assertEquals(30, TrashPolicy.getRemainingDays(deletedDate, deletedDate + 1, 30));
        assertEquals(29, TrashPolicy.getRemainingDays(deletedDate, deletedDate + DAY + 1, 30));
        assertEquals(1, TrashPolicy.getRemainingDays(deletedDate,
                deletedDate + 29 * DAY + 1, 30));
        assertEquals(0, TrashPolicy.getRemainingDays(deletedDate,
                deletedDate + 30 * DAY, 30));
        assertEquals(0, TrashPolicy.getRemainingDays(deletedDate,
                deletedDate + 31 * DAY, 30));
    }

    @Test
    public void expirationIncludesExactBoundary() {
        long deletedDate = NOW - 30 * DAY;
        assertFalse(TrashPolicy.isExpired(deletedDate, deletedDate + 30 * DAY - 1, 30));
        assertTrue(TrashPolicy.isExpired(deletedDate, deletedDate + 30 * DAY, 30));
        assertTrue(TrashPolicy.isExpired(deletedDate, deletedDate + 30 * DAY + 1, 30));
    }

    @Test
    public void legacyRowsReceiveFullRetentionBeforeCleanup() {
        assertFalse(TrashPolicy.isExpired(0, NOW, 30));
        assertEquals(30, TrashPolicy.getRemainingDays(0, NOW, 30));
        long stampedDate = NOW;
        assertFalse(TrashPolicy.isExpired(stampedDate, NOW, 30));
        assertEquals(30, TrashPolicy.getRemainingDays(stampedDate, NOW, 30));
    }

    @Test
    public void customRetentionChangesExpirationAndRemainingDays() {
        long deletedDate = NOW - 6 * DAY;
        assertEquals(1, TrashPolicy.getRemainingDays(deletedDate, NOW, 7));
        assertFalse(TrashPolicy.isExpired(deletedDate, NOW, 7));
        assertTrue(TrashPolicy.isExpired(deletedDate, NOW + DAY, 7));
    }
}
