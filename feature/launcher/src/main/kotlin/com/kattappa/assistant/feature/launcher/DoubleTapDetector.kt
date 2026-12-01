package com.kattappa.assistant.feature.launcher

/**
 * Pairs up quick taps: [onTap] answers true on the second tap of a pair whose taps were no more than [gapMillis] apart.
 * A tap in the bottom strip never counts and cancels a pair in progress, so the strip's own shortcut cannot lock the
 * phone. After a pair the count starts again, so four quick taps are two pairs.
 */
class DoubleTapDetector(
    private val clock: () -> Long = System::currentTimeMillis,
    private val gapMillis: Long = DEFAULT_GAP_MILLIS,
) {
    private var count = 0
    private var last = 0L

    fun onTap(inBottomStrip: Boolean): Boolean {
        if (inBottomStrip) {
            count = 0
            return false
        }
        val now = clock()
        if (count > 0 && (now < last || now - last > gapMillis)) count = 0
        count++
        last = now
        if (count < 2) return false
        count = 0
        return true
    }

    companion object {
        const val DEFAULT_GAP_MILLIS = 350L
    }
}
