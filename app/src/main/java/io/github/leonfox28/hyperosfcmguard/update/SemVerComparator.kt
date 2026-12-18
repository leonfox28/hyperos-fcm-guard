package io.github.leonfox28.hyperosfcmguard.update

object SemVerComparator {

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

    /**
     * Returns > 0 if [remote] is newer than [current], 0 if equal, < 0 if older.
     */
    fun compare(remote: String, current: String): Int {
        val rParts = parseNumericParts(normalize(remote))
        val cParts = parseNumericParts(normalize(current))
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv.compareTo(cv)
        }
        // If numeric parts match, a stable release (no prerelease suffix) is newer than a prerelease.
        val rPre = remote.trim().contains('-')
        val cPre = current.trim().contains('-')
        return when {
            !rPre && cPre -> 1
            rPre && !cPre -> -1
            else -> 0
        }
    }

    fun isNewer(remote: String, current: String): Boolean = compare(remote, current) > 0

    private fun parseNumericParts(version: String): List<Int> =
        version.split('.').map { token -> token.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}
