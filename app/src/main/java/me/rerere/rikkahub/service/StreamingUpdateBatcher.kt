package me.rerere.rikkahub.service

/** Coalesces cumulative message snapshots while retaining the newest snapshot for final flush. */
internal class StreamingUpdateBatcher<T>(private val intervalMillis: Long = 80L) {
    private var lastPublishedAtMillis: Long? = null
    private var pending: T? = null
    private var hasPending = false

    fun offer(value: T, nowMillis: Long): T? {
        val last = lastPublishedAtMillis
        if (last == null || nowMillis - last >= intervalMillis) {
            pending = null
            hasPending = false
            lastPublishedAtMillis = nowMillis
            return value
        }
        pending = value
        hasPending = true
        return null
    }

    fun flush(): T? {
        if (!hasPending) return null
        val value = pending
        pending = null
        hasPending = false
        return value
    }
}
