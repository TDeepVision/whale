package com.whale.app.core.update

/** A version as https://semver.org orders it. Build metadata (`+…`) does not count. */
data class SemVer(val major: Long, val minor: Long, val patch: Long, val preRelease: List<String> = emptyList()) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        val core = compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
        return if (core != 0) core else comparePreRelease(preRelease, other.preRelease)
    }

    companion object {
        private val PATTERN = Regex("""[vV]?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+[0-9A-Za-z.-]+)?""")

        /** Reads `1.2.3`, `v1.2.3` or `1.2.3-beta.1`; `null` when [text] is not a version. */
        fun parse(text: String): SemVer? {
            val (major, minor, patch, pre) = PATTERN.matchEntire(text.trim())?.destructured ?: return null
            return SemVer(
                major.toLongOrNull() ?: return null,
                minor.toLongOrNull() ?: return null,
                patch.toLongOrNull() ?: return null,
                if (pre.isEmpty()) emptyList() else pre.split('.'),
            )
        }

        /** A pre-release comes before its release; numbers compare as numbers and come before words. */
        private fun comparePreRelease(a: List<String>, b: List<String>): Int {
            if (a.isEmpty() || b.isEmpty()) return b.size.compareTo(a.size)
            a.zip(b).forEach { (x, y) ->
                val left = x.toBigIntegerOrNull()
                val right = y.toBigIntegerOrNull()
                val order = when {
                    left != null && right != null -> left.compareTo(right)
                    left != null -> -1
                    right != null -> 1
                    else -> x.compareTo(y)
                }
                if (order != 0) return order
            }
            return a.size.compareTo(b.size)
        }
    }
}
