package me.rerere.rikkahub.utils

/** Replace unpaired UTF-16 surrogate code units before persisting JSON text in SQLite. */
fun String.replaceLoneSurrogates(): String {
    var builder: StringBuilder? = null
    var i = 0
    while (i < length) {
        val c = this[i]
        if (c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) {
            builder?.append(c)?.append(this[i + 1])
            i += 2
            continue
        }
        if (c in '\uD800'..'\uDFFF') {
            if (builder == null) builder = StringBuilder(length).append(this, 0, i)
            builder.append('\uFFFD')
        } else {
            builder?.append(c)
        }
        i++
    }
    return builder?.toString() ?: this
}

/**
 * Restore a quote/backslash swallowed by malformed UTF-16 conversion.
 * Valid emoji can share these low-surrogate values (e.g. 👜), so only repair
 * a single unambiguous candidate; otherwise leave the original row untouched.
 */
fun String.splitSqliteMergedSurrogates(): String {
    var candidateIndex = -1
    var candidateChar = '\u0000'
    var candidates = 0
    var i = 0
    while (i < length - 1) {
        val high = this[i]
        val low = this[i + 1]
        if (high.isHighSurrogate() && low.isLowSurrogate()) {
            val swallowed = (low.code and 0x3FF).toChar()
            if (swallowed == '"' || swallowed == '\\') {
                candidates++
                candidateIndex = i
                candidateChar = swallowed
            }
            i += 2
        } else i++
    }
    if (candidates != 1) return this
    return buildString(length + 1) {
        append(this@splitSqliteMergedSurrogates, 0, candidateIndex)
        append('\uFFFD')
        append(candidateChar)
        append(this@splitSqliteMergedSurrogates, candidateIndex + 2, this@splitSqliteMergedSurrogates.length)
    }
}
