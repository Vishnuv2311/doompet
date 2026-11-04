package android.net

import android.os.Parcel

// The JVM's android.jar can't make a Uri (Uri.parse returns null and Uri.EMPTY is null), and Uri's constructor is
// package-private. This stand-in lives in Uri's package so tests can hold a photo that isn't null; it reads nothing.
class TestUri(private val text: String = "content://test/photo") : Uri() {
    override fun buildUpon(): Builder? = null
    override fun getAuthority(): String? = null
    override fun getEncodedAuthority(): String? = null
    override fun getEncodedFragment(): String? = null
    override fun getEncodedPath(): String? = null
    override fun getEncodedQuery(): String? = null
    override fun getEncodedSchemeSpecificPart(): String? = null
    override fun getEncodedUserInfo(): String? = null
    override fun getFragment(): String? = null
    override fun getHost(): String? = null
    override fun getLastPathSegment(): String? = null
    override fun getPath(): String? = null
    override fun getPathSegments(): List<String> = emptyList()
    override fun getPort(): Int = -1
    override fun getQuery(): String? = null
    override fun getScheme(): String? = null
    override fun getSchemeSpecificPart(): String? = null
    override fun getUserInfo(): String? = null
    override fun isHierarchical(): Boolean = false
    override fun isRelative(): Boolean = false
    override fun toString(): String = text
    override fun describeContents(): Int = 0
    override fun writeToParcel(dest: Parcel, flags: Int) = Unit
    override fun equals(other: Any?): Boolean = other is TestUri && other.text == text
    override fun hashCode(): Int = text.hashCode()
}
