package com.dewijones.outdoorar.ar.capture

class BoundedBuffer<T>(private val maxItems: Int) {
    private val items = ArrayDeque<T>()

    var addedCount = 0
        private set

    var droppedCount = 0
        private set

    init {
        require(maxItems > 0) { "BoundedBuffer needs room for at least one item, got $maxItems" }
    }

    val size: Int
        get() = items.size

    fun add(item: T) {
        if (items.size >= maxItems) {
            items.removeFirst()
            droppedCount++
        }
        items.addLast(item)
        addedCount++
    }

    fun newestOrNull(): T? = items.lastOrNull()

    fun forgetWhile(isTooOld: (T) -> Boolean) {
        while (items.isNotEmpty() && isTooOld(items.first())) items.removeFirst()
    }

    fun addedSince(count: Int): List<T> = items.takeLast((addedCount - count).coerceIn(0, items.size))

    fun toList(): List<T> = items.toList()

    fun clear() = items.clear()
}
