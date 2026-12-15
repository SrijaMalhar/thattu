package com.srijamalhar.thattu.core.acoustic

/** One tap cut out of a live stream: background first, then the tap from [onsetIndex]. */
class TapWindow(val samples: FloatArray, val onsetIndex: Int, val absoluteOnset: Long)

/**
 * Turns a live audio stream into tap windows. Keeps a one-second ring buffer, runs the
 * [TapDetector], and hands back each tap once enough audio after its onset has arrived.
 */
class TapWindower(
    private val sampleRate: Int,
    preMs: Int = 10,
    postMs: Int = 80,
    private val detector: TapDetector = TapDetector(sampleRate),
) {
    private val pre = sampleRate * preMs / 1000
    private val post = sampleRate * postMs / 1000
    private val history = FloatArray(sampleRate)
    private val pending = ArrayDeque<Long>()
    private var total = 0L

    fun process(chunk: FloatArray): List<TapWindow> {
        for (i in chunk.indices) history[((total + i) % history.size).toInt()] = chunk[i]
        total += chunk.size
        pending.addAll(detector.process(chunk))

        val ready = ArrayList<TapWindow>(1)
        while (pending.isNotEmpty() && total >= pending.first() + post) {
            val onset = pending.removeFirst()
            val from = maxOf(onset - pre, total - history.size, 0L)
            val to = onset + post
            val window = FloatArray((to - from).toInt()) { history[((from + it) % history.size).toInt()] }
            ready += TapWindow(window, (onset - from).toInt(), onset)
        }
        return ready
    }
}
