package dev.vishnuv.realitycheck.ui.share

// The names in `cacheDir/shared/` an export may delete: its own kind (prefix and suffix), except the file it just made.
// Each export clears only its own old files, so a pack and a card shared in a row don't remove each other's.
fun clearable(names: List<String>, prefix: String, suffix: String, keep: String?): List<String> =
    names.filter { it.startsWith(prefix) && it.endsWith(suffix) && it != keep }
