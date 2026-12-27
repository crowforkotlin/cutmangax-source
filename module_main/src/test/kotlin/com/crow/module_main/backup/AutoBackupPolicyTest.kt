package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupPolicyTest {
    @Test
    fun intervalAndRetentionOptionsMatchProductChoices() {
        assertEquals(listOf(1, 3, 7), AutoBackupPolicy.INTERVAL_DAY_OPTIONS)
        assertEquals(listOf(1, 3, 5, 10), AutoBackupPolicy.RETENTION_OPTIONS)
        assertEquals(3, AutoBackupPolicy.DEFAULT_INTERVAL_DAYS)
        assertEquals(3, AutoBackupPolicy.DEFAULT_RETENTION_COUNT)
    }

    @Test
    fun normalizeFallsBackToDefaultsForInvalidValues() {
        assertEquals(1, AutoBackupPolicy.normalizeIntervalDays(1))
        assertEquals(3, AutoBackupPolicy.normalizeIntervalDays(3))
        assertEquals(7, AutoBackupPolicy.normalizeIntervalDays(7))
        assertEquals(3, AutoBackupPolicy.normalizeIntervalDays(0))
        assertEquals(3, AutoBackupPolicy.normalizeIntervalDays(2))
        assertEquals(1, AutoBackupPolicy.normalizeRetentionCount(1))
        assertEquals(5, AutoBackupPolicy.normalizeRetentionCount(5))
        assertEquals(10, AutoBackupPolicy.normalizeRetentionCount(10))
        assertEquals(3, AutoBackupPolicy.normalizeRetentionCount(0))
        assertEquals(3, AutoBackupPolicy.normalizeRetentionCount(4))
    }

    @Test
    fun intervalMillisMatchesDayLength() {
        assertEquals(86_400_000L, AutoBackupPolicy.intervalMillis(1))
        assertEquals(259_200_000L, AutoBackupPolicy.intervalMillis(3))
        assertEquals(604_800_000L, AutoBackupPolicy.intervalMillis(7))
        // 非法值按默认 3 天处理，避免 JobScheduler 收到异常周期。
        assertEquals(259_200_000L, AutoBackupPolicy.intervalMillis(2))
    }

    @Test
    fun selectsOldestOwnBackupsBeyondRetention() {
        val names = (1..6).map { backupName(it) }
        val expected = listOf(backupName(1), backupName(2), backupName(3))
        assertEquals(expected, AutoBackupPolicy.staleBackups(names, 3))
        assertEquals(listOf(backupName(1)), AutoBackupPolicy.staleBackups(names, 5))
        assertEquals(emptyList<String>(), AutoBackupPolicy.staleBackups(names, 10))
    }

    @Test
    fun keepOneDeletesAllButNewestOwnBackup() {
        val names = (1..4).map { backupName(it) }
        val expected = listOf(backupName(1), backupName(2), backupName(3))
        assertEquals(expected, AutoBackupPolicy.staleBackups(names, 1))
    }

    @Test
    fun cleanupIgnoresForeignTempAndDuplicateNames() {
        val own = (1..3).map { backupName(it) }
        val foreign =
            listOf(
                "notes.json",
                "auto-backup-20260104-120000-000.json.bak",
                "auto-backup-20260104-120000-000.txt",
                "auto-backup-20260104-120000-00.json",
                ".auto-backup-20260105-120000-000.tmp",
            )
        val names = own + foreign + own.first()
        val expected = listOf(backupName(1), backupName(2))
        assertEquals(expected, AutoBackupPolicy.staleBackups(names, 1))
    }

    @Test
    fun protectedNewBackupIsKeptEvenWhenClockMovesBackwards() {
        val names = (1..4).map { backupName(it) }
        val expected = listOf(backupName(2))
        val actual =
            AutoBackupPolicy.staleBackups(
                names = names,
                keep = 3,
                protect = backupName(1),
            )
        assertEquals(expected, actual)
    }

    @Test
    fun keepOneRetainsOnlyProtectedNewBackupWhenClockMovesBackwards() {
        val names = (1..4).map { backupName(it) }
        // 保留 1 份时受保护的新备份占用唯一名额，其余旧备份全部淘汰。
        val expected = listOf(backupName(2), backupName(3), backupName(4))
        val actual =
            AutoBackupPolicy.staleBackups(
                names = names,
                keep = 1,
                protect = backupName(1),
            )
        assertEquals(expected, actual)
    }

    @Test
    fun emptyInputNeedsNoCleanup() {
        assertTrue(AutoBackupPolicy.staleBackups(emptyList(), 1).isEmpty())
        assertTrue(AutoBackupPolicy.staleBackups(listOf("other.json"), 3).isEmpty())
    }

    @Test
    fun namingUsesStrictOwnPatternAndAvoidsCollisions() {
        val timeMs = 1_700_000_000_000L
        val first = AutoBackupPolicy.backupFileName(timeMs)
        assertTrue(AutoBackupPolicy.isOwnBackupFileName(first))
        assertFalse(AutoBackupPolicy.isOwnTempFileName(first))

        val second = AutoBackupPolicy.backupFileName(timeMs, setOf(first))
        assertTrue(second != first)
        assertTrue(AutoBackupPolicy.isOwnBackupFileName(second))
        assertTrue(second.startsWith(first.removeSuffix(AutoBackupPolicy.BACKUP_FILE_SUFFIX)))

        val temp = AutoBackupPolicy.tempFileName(timeMs)
        assertTrue(AutoBackupPolicy.isOwnTempFileName(temp))
        assertFalse(AutoBackupPolicy.isOwnBackupFileName(temp))
        assertFalse(AutoBackupPolicy.isOwnBackupFileName("$temp.tmp"))
        assertFalse(AutoBackupPolicy.isOwnBackupFileName("auto-backup-20260101-120000-000.JSON"))
    }

    private fun backupName(day: Int): String {
        val dayText = day.toString().padStart(2, '0')
        return "auto-backup-202601$dayText-120000-000.json"
    }
}
