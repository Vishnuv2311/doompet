package dev.vishnuv.realitycheck.util

// Whether a URI handed to DoomPet (VIEW, Share, the clipboard) is content another app shares, so it's safe to read.
// Never a file path (it could point into this app's own storage), and never one of this app's own providers, even
// behind a "<user>@" prefix: ContentResolver drops that prefix and opens the provider named after it.
fun isSharedByAnotherApp(scheme: String?, authority: String?, ownPackage: String): Boolean {
    if (scheme != "content" || authority.isNullOrEmpty()) return false
    val provider = authority.substringAfterLast('@')
    if (provider.isEmpty()) return false
    return provider != ownPackage && !provider.startsWith("$ownPackage.")
}
