package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

// Installs into store for a caller that may be stopped at any time (a scene page that closes). install puts the
// pack in and returns its local id. It always runs to the end, so no install is cut off halfway; if the caller was
// stopped by then, nobody holds the new id any more, so the copy is deleted again and the cancellation goes on.
// The id is kept outside the withContext because a stopped caller never gets its result: the resume itself throws.
suspend fun installUnlessStopped(store: PackStore, install: () -> String): String {
    var localId: String? = null
    try {
        withContext(NonCancellable + Dispatchers.IO) { localId = install() }
    } catch (e: CancellationException) {
        localId?.let { id -> withContext(NonCancellable + Dispatchers.IO) { store.delete(id) } }
        throw e
    }
    return checkNotNull(localId)
}

// Installs a pack from the market and keeps it only if it plays: plays is asked with the new local id (the app
// asks Scenes.prepareInstalled). A pack whose frames won't decode is deleted again and PackRejected thrown, so the
// caller drops its download and nothing of it stays on the phone.
fun installChecked(store: PackStore, pack: Pack, plays: (String) -> Boolean): String {
    val localId = store.install(pack).localId
    val ok = try {
        plays(localId)
    } catch (e: CancellationException) {
        store.delete(localId)
        throw e
    } catch (e: Exception) {
        false
    }
    if (!ok) {
        store.delete(localId)
        throw PackRejected("frames won't decode")
    }
    return localId
}
