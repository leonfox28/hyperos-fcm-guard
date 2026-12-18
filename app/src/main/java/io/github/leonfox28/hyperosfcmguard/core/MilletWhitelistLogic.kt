package io.github.leonfox28.hyperosfcmguard.core

/**
 * Pure, side-effect-free parser and merger for HyperOS's `Settings.System.MILLET_NO_RESTRICT_APP`
 * comma-separated package whitelist.
 */
object MilletWhitelistLogic {

    const val SETTING_KEY = "MILLET_NO_RESTRICT_APP"
    const val GMS_PACKAGE = "com.google.android.gms"

    fun parsePackages(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        raw.split(',').forEach { entry ->
            val trimmed = entry.trim()
            if (trimmed.isNotEmpty()) {
                seen.add(trimmed)
            }
        }
        return seen.toList()
    }

    fun formatPackages(packages: Collection<String>): String =
        packages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")

    data class MergeOutcome(
        val changed: Boolean,
        val added: List<String>,
        val mergedList: List<String>,
        val formatted: String,
    )

    /**
     * Preserves all existing entries already present in `raw` and appends any missing packages
     * from `requiredPackages` (always guaranteeing [GMS_PACKAGE] if [ensureGms] is true).
     */
    fun mergeRequiredPackages(
        raw: String?,
        requiredPackages: Collection<String>,
        ensureGms: Boolean = true,
    ): MergeOutcome {
        val existing = parsePackages(raw)
        val merged = LinkedHashSet<String>(existing)
        val added = mutableListOf<String>()

        val targets = LinkedHashSet<String>()
        if (ensureGms) targets.add(GMS_PACKAGE)
        requiredPackages.forEach { pkg ->
            val trimmed = pkg.trim()
            if (trimmed.isNotEmpty()) targets.add(trimmed)
        }

        for (pkg in targets) {
            if (merged.add(pkg)) {
                added.add(pkg)
            }
        }

        val finalList = merged.toList()
        return MergeOutcome(
            changed = added.isNotEmpty(),
            added = added,
            mergedList = finalList,
            formatted = formatPackages(finalList),
        )
    }

    fun removePackage(raw: String?, packageName: String): String {
        val target = packageName.trim()
        val remaining = parsePackages(raw).filterNot { it == target }
        return formatPackages(remaining)
    }
}
