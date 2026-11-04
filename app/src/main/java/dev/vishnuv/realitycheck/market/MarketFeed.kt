package dev.vishnuv.realitycheck.market

import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.StorageException

// What the market screen has to show. A failed refresh never blanks a loaded list: it stays, marked offline.
sealed interface MarketFeed {
    data object Loading : MarketFeed
    data class Ready(val listings: List<Listing>, val offline: Boolean) : MarketFeed
}

fun nextFeed(previous: MarketFeed, result: Result<List<Listing>>): MarketFeed =
    result.fold(
        onSuccess = { MarketFeed.Ready(it, offline = false) },
        onFailure = { MarketFeed.Ready((previous as? MarketFeed.Ready)?.listings.orEmpty(), offline = true) },
    )

// A pack that PackReader refused (a server bug or a damaged cache file). The reason is from the pack: never logged.
class PackRejected(reason: String) : Exception(reason)

// Not signed in when the market needed an account
class SignedOutException : Exception("Sign in first")

enum class MarketError { Gone, Broken, Offline, SignedOut, Refused }

// What went wrong, in the terms the screens speak. Anything unknown is treated as no network, which a retry fixes.
fun marketError(e: Throwable): MarketError {
    var cause: Throwable? = e
    var depth = 0
    while (cause != null && depth < MAX_CAUSES) {
        when (cause) {
            is PackRejected -> return MarketError.Broken
            is SignedOutException -> return MarketError.SignedOut
            is StorageException -> when (cause.errorCode) {
                StorageException.ERROR_OBJECT_NOT_FOUND -> return MarketError.Gone
                StorageException.ERROR_NOT_AUTHENTICATED -> return MarketError.SignedOut
            }
            is FirebaseFunctionsException -> when (cause.code) {
                FirebaseFunctionsException.Code.NOT_FOUND -> return MarketError.Gone
                FirebaseFunctionsException.Code.UNAUTHENTICATED -> return MarketError.SignedOut
                FirebaseFunctionsException.Code.FAILED_PRECONDITION,
                FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED,
                FirebaseFunctionsException.Code.ALREADY_EXISTS,
                FirebaseFunctionsException.Code.INVALID_ARGUMENT,
                FirebaseFunctionsException.Code.PERMISSION_DENIED,
                -> return MarketError.Refused
                else -> Unit
            }
        }
        cause = cause.cause.takeIf { it !== cause }
        depth++
    }
    return MarketError.Offline
}

private const val MAX_CAUSES = 5

// Why someone reports a listing; the words are the server's (reportListing)
enum class MarketReportReason(val wire: String) {
    SEXUAL("sexual"),
    VIOLENT("violent"),
    HATE("hate"),
    REAL_PERSON("real_person"),
    COPIED("copied"),
    OTHER("other"),
}
