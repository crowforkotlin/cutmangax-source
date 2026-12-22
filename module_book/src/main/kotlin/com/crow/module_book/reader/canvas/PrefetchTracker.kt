package com.crow.module_book.reader.canvas

/** 每个请求独立占位，URL 相同的旧回调不能移除新请求。取消可能同步回调，始终在锁外执行。 */
internal class PrefetchTracker<T : Any>(
    private val historyLimit: Int,
    private val cancel: (T) -> Unit,
) {
    private class Entry<T>(
        val ticket: Any,
        var handle: T? = null,
    )

    private val active = mutableMapOf<String, Entry<T>>()
    private val completed = LinkedHashSet<String>()

    fun reserveWindow(urls: Set<String>): Map<String, Any> {
        val obsolete = mutableListOf<T>()
        val pending = linkedMapOf<String, Any>()
        synchronized(this) {
            val iterator = active.iterator()
            while (iterator.hasNext()) {
                val (url, entry) = iterator.next()
                if (url !in urls) {
                    iterator.remove()
                    entry.handle?.let(obsolete::add)
                }
            }
            for (url in urls) {
                if (url in active || url in completed) continue
                val ticket = Any()
                active[url] = Entry(ticket)
                pending[url] = ticket
            }
        }
        obsolete.forEach(cancel)
        return pending
    }

    fun register(
        url: String,
        ticket: Any,
        handle: T,
    ) {
        synchronized(this) {
            val current = active[url]
            if (current != null && current.ticket === ticket) {
                current.handle = handle
                return
            }
        }
        cancel(handle)
    }

    @Synchronized
    fun onFinished(
        url: String,
        ticket: Any,
        succeeded: Boolean,
    ) {
        if (active[url]?.ticket !== ticket) return
        active.remove(url)
        if (succeeded) {
            completed.add(url)
            if (completed.size > historyLimit) completed.remove(completed.first())
        }
    }

    fun clearAll() {
        val obsolete =
            synchronized(this) {
                val handles = active.values.mapNotNull { it.handle }
                active.clear()
                completed.clear()
                handles
            }
        obsolete.forEach(cancel)
    }
}
