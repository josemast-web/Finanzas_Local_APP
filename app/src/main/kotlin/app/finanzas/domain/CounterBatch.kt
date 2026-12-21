package app.finanzas.domain

/** Groups high-frequency diagnostic increments; at most [size] - 1 counts are lost if the process dies. */
class CounterBatch(private val size: Int) {
    private var pending = 0

    init {
        require(size > 0)
    }

    /** Adds one and returns the amount to persist now, or zero while the batch is still filling. */
    @Synchronized
    fun add(): Int {
        pending++
        if (pending < size) return 0
        return pending.also { pending = 0 }
    }
}
