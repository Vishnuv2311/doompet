package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.pack.Pack
import dev.vishnuv.realitycheck.pack.PackStore
import kotlinx.coroutines.CancellationException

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
