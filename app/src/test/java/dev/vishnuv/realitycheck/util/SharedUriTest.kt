package dev.vishnuv.realitycheck.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedUriTest {
    private val pkg = "dev.vishnuv.realitycheck"

    @Test
    fun anotherAppsContentIsRead() {
        assertTrue(isSharedByAnotherApp("content", "com.android.providers.downloads.documents", pkg))
        assertTrue(isSharedByAnotherApp("content", "media", pkg))
    }

    @Test
    fun ownFileProviderIsRefused() {
        assertFalse(isSharedByAnotherApp("content", "$pkg.files", pkg))
    }

    // ContentResolver drops a "<user>@" prefix and opens the provider named after it, so the prefix can't hide our own
    @Test
    fun ownFileProviderBehindAUserPrefixIsRefused() {
        assertFalse(isSharedByAnotherApp("content", "0@$pkg.files", pkg))
        assertFalse(isSharedByAnotherApp("content", "10@$pkg.files", pkg))
        assertFalse(isSharedByAnotherApp("content", "@$pkg.files", pkg))
    }

    @Test
    fun anyOwnProviderIsRefused() {
        assertFalse(isSharedByAnotherApp("content", "$pkg.androidx-startup", pkg))
        assertFalse(isSharedByAnotherApp("content", "0@$pkg.firebaseinitprovider", pkg))
    }

    @Test
    fun filePathsAndBlankAuthoritiesAreRefused() {
        assertFalse(isSharedByAnotherApp("file", "", pkg))
        assertFalse(isSharedByAnotherApp("file", null, pkg))
        assertFalse(isSharedByAnotherApp(null, "media", pkg))
        assertFalse(isSharedByAnotherApp("content", null, pkg))
        assertFalse(isSharedByAnotherApp("content", "", pkg))
        assertFalse(isSharedByAnotherApp("content", "0@", pkg))
    }

    @Test
    fun aLookalikeAuthorityOfAnotherAppIsRead() {
        assertTrue(isSharedByAnotherApp("content", "${pkg}x.files", pkg))
    }
}
