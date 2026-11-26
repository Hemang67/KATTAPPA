package com.kattappa.assistant.updater

/** Strict X.Y.Z version (an optional leading "v" is accepted when parsing tags). */
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {

    /** Matches the app's versionCode scheme: X*10000 + Y*100 + Z. */
    val versionCode: Int get() = major * 10000 + minor * 100 + patch

    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)$""")

        fun parse(s: String): SemVer? {
            val (a, b, c) = PATTERN.matchEntire(s.trim())?.destructured ?: return null
            return SemVer(a.toInt(), b.toInt(), c.toInt())
        }
    }
}
