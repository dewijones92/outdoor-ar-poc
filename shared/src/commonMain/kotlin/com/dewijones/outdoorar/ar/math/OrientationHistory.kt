package com.dewijones.outdoorar.ar.math

class OrientationHistory(private val keepNanos: Long = 500_000_000L) {
    private val entries = ArrayDeque<Entry>()

    fun add(
        orientation: DisplayAlignedRotation,
        display: DisplayRotation,
        atNanos: Long,
    ) {
        val newest = entries.lastOrNull()
        if (newest != null) {
            if (newest.display != display || atNanos < newest.atNanos) entries.clear()
            if (atNanos == newest.atNanos) entries.removeLastOrNull()
        }
        entries.addLast(Entry(orientation, display, atNanos))
        while (entries.first().atNanos < atNanos - keepNanos) entries.removeFirst()
    }

    fun at(atNanos: Long): DisplayAlignedRotation? {
        val newest = entries.lastOrNull() ?: return null
        if (atNanos >= newest.atNanos) return newest.orientation
        val beforeIndex = entries.indexOfLast { it.atNanos <= atNanos }
        if (beforeIndex < 0) return null
        val before = entries[beforeIndex]
        val after = entries[beforeIndex + 1]
        val fraction = (atNanos - before.atNanos).toDouble() / (after.atNanos - before.atNanos)
        return before.orientation.slerp(after.orientation, fraction.toFloat())
    }

    fun clear() = entries.clear()

    private class Entry(
        val orientation: DisplayAlignedRotation,
        val display: DisplayRotation,
        val atNanos: Long,
    )
}
