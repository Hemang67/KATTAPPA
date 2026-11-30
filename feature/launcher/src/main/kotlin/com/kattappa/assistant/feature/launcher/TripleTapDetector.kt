package com.kattappa.assistant.feature.launcher

/**
 * Counts taps that follow each other closely: [onTap] answers true on the third tap of a run whose taps were each no
 * more than [gapMillis] after the one before. A slow tap (or a clock that jumped back) starts the count again, and
 * after a trigger the count starts from zero.
 */
class TripleTapDetector(
    private val clock: () -> Long = System::currentTimeMillis,
    private val gapMillis: Long = DEFAULT_GAP_MILLIS,
) {
    private var count = 0
    private var last = 0L

    fun onTap(): Boolean {
        val now = clock()
        if (count > 0 && (now < last || now - last > gapMillis)) count = 0
        count++
        last = now
        if (count < TAPS) return false
        count = 0
        return true
    }

    companion object {
        const val DEFAULT_GAP_MILLIS = 600L
        private const val TAPS = 3
    }
}
