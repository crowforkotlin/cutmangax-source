package com.crow.module_main.backup

enum class ProgressKind { CHAPTER, COMIC_PAGE, NOVEL_POSITION }

data class ProgressKey(
    val kind: ProgressKind,
    val account: String,
    val book: String,
    val detail: String = "",
)

enum class ConflictChoice { NEWEST, LOCAL, BACKUP }

data class ProgressConflictPolicy(
    val default: ConflictChoice = ConflictChoice.NEWEST,
    val categories: Map<ProgressKind, ConflictChoice> = emptyMap(),
    val exceptions: Map<ProgressKey, ConflictChoice> = emptyMap(),
    val reviewedTimes: Map<ProgressKey, Long>? = null,
    val onlyMissing: Boolean = false,
) {
    fun choice(key: ProgressKey): ConflictChoice {
        if (onlyMissing) return ConflictChoice.LOCAL
        if (reviewedTimes != null && key !in reviewedTimes) return default
        return exceptions[key] ?: categories[key.kind] ?: default
    }

    fun shouldWrite(
        key: ProgressKey,
        local: Long?,
        incoming: Long,
    ): Boolean {
        if (incoming < 0L) return false
        if (reviewedTimes?.containsKey(key) == true && reviewedTimes[key] != local) return false
        if (local == null) return true
        val currentChoice = choice(key)
        if (currentChoice == ConflictChoice.BACKUP && reviewedTimes?.containsKey(key) == true) return true
        return shouldWriteRestoredProgress(local, incoming, currentChoice == ConflictChoice.LOCAL)
    }

    fun shouldWriteNovel(
        key: ProgressKey,
        local: Long?,
        incoming: Long,
    ): Boolean {
        if (!shouldWrite(key, local, incoming)) return false
        return local == null || local > 0L ||
            (choice(key) == ConflictChoice.BACKUP && reviewedTimes?.containsKey(key) == true)
    }
}

data class ProgressConflict(
    val key: ProgressKey,
    val label: String,
    val localTime: Long,
    val backupTime: Long,
    val localPosition: DisplayProgress,
    val backupPosition: DisplayProgress,
)

sealed interface DisplayProgress {
    data class Chapter(
        val name: String,
    ) : DisplayProgress

    data class Page(
        val page: Int,
    ) : DisplayProgress

    data class Novel(
        val chapterIndex: Int,
        val atEnd: Boolean,
        val paragraph: Int?,
        val character: Int?,
    ) : DisplayProgress
}

data class ProgressConflictPreview(
    val entries: List<ProgressConflict>,
    val counts: Map<ProgressKind, Int>,
    val times: Map<ProgressKey, Long>,
)

internal fun ChapterProgressBackup.progressKey() = ProgressKey(ProgressKind.CHAPTER, account, bookUuid, chapterType.toString())

internal fun ComicPageProgressBackup.progressKey() = ProgressKey(ProgressKind.COMIC_PAGE, account, comicUuid)

internal fun NovelPositionBackup.progressKey() = ProgressKey(ProgressKind.NOVEL_POSITION, account, pathword, volumeId)
