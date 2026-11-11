package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import com.google.firebase.Timestamp
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import java.util.Locale

// One scene in the market, as the app uses it. Never holds a uid: a creator is the server's opaque id and a handle.
data class Listing(
    val id: String,
    val name: String,
    val idea: String,
    val style: KitStyle,
    val frames: Int,
    val bytes: Long,
    val stages: List<Float>,
    val stills: List<String>,
    val pack: String,
    val revision: Int,
    val handle: String,
    val creator: String,
    val sets: List<String>,
    val rank: Int,
    val publishedAt: Long,
    // Use counts the server rolls up every hour; a listing the roll-up hasn't reached reads as 0
    val uses: Long = 0,
    val week: Long = 0,
    val lastWeek: Long = 0,
    val hot: Double = 0.0,
)

private const val MAX_NAME = 40
private const val MAX_IDEA = 500
private const val MAX_FRAMES = 300

private val LISTING_ID = Regex("[A-Za-z0-9_-]{1,128}")
private val CREATOR = Regex("[0-9a-f]{16}")
private val PATH_SEGMENT = Regex("[A-Za-z0-9_.-]+")

internal fun isCreatorId(value: String) = CREATOR.matches(value)

// A listing document from Firestore, which is untrusted. Anything that isn't a live, well-formed listing is null,
// so a bad document is dropped from the list and never crashes it. Keys the app doesn't know are ignored.
fun parseListing(id: String, data: Map<String, Any?>): Listing? {
    if (!LISTING_ID.matches(id)) return null
    if (data["status"] != "live") return null
    val name = data["name"] as? String ?: return null
    if (name.isBlank() || name.length > MAX_NAME) return null
    val idea = when (val raw = data["idea"]) {
        null -> ""
        is String -> raw
        else -> return null
    }
    if (idea.length > MAX_IDEA) return null
    val style = KitStyle.entries.firstOrNull { it.name == data["style"] } ?: return null
    val frames = wholeInt(data["frames"]) ?: return null
    if (frames < 1 || frames > MAX_FRAMES) return null
    val bytes = wholeLong(data["bytes"]) ?: return null
    if (bytes < 0) return null
    val stages = (data["stages"] as? List<*>)?.map { fraction(it) ?: return null } ?: return null
    if (stages.isEmpty()) return null
    val stills = (data["stills"] as? List<*>)?.map { it as? String ?: return null } ?: return null
    if (stills.size != stages.size || stills.any { !isMarketPath(id, it) }) return null
    val pack = data["pack"] as? String ?: return null
    if (!isMarketPath(id, pack)) return null
    val revision = wholeInt(data["revision"]) ?: return null
    if (revision < 1) return null
    val handle = data["handle"] as? String ?: return null
    if (!Handles.PATTERN.matches(handle)) return null
    val creator = data["creator"] as? String ?: return null
    if (!isCreatorId(creator)) return null
    val sets = (data["sets"] as? List<*>)?.map { it as? String ?: return null } ?: return null
    val rank = wholeInt(data["rank"]) ?: return null
    val publishedAt = (data["publishedAt"] as? Timestamp)?.let { it.seconds * 1000 + it.nanoseconds / 1_000_000 } ?: return null
    // Counts are only for sorting and showing, so a missing or bad one is 0 and never drops the listing
    val uses = wholeLong(data["uses"])?.takeIf { it >= 0 } ?: 0
    val week = wholeLong(data["week"])?.takeIf { it >= 0 } ?: 0
    val lastWeek = wholeLong(data["lastWeek"])?.takeIf { it >= 0 } ?: 0
    val hot = (data["hot"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0
    return Listing(id, name, idea, style, frames, bytes, stages, stills, pack, revision, handle, creator, sets, rank, publishedAt, uses, week, lastWeek, hot)
}

// A Storage path inside this listing's own folder, made of plain names. Nothing else is fetched on a listing's say-so.
private fun isMarketPath(listingId: String, path: String): Boolean {
    val prefix = "market/$listingId/"
    if (!path.startsWith(prefix)) return false
    val segments = path.substring(prefix.length).split('/')
    // A segment of only dots (".", "..") names a folder, not a file
    return segments.all { PATH_SEGMENT.matches(it) && !it.contains("..") && it.any { c -> c != '.' } }
}

// Firestore hands back whole numbers as Long, and sometimes as Double. A fraction, NaN or a text is no number.
private fun wholeLong(value: Any?): Long? = when (value) {
    is Long -> value
    is Int -> value.toLong()
    is Double -> value.takeIf { it.isFinite() && it == Math.floor(it) && Math.abs(it) < 9.0e15 }?.toLong()
    else -> null
}

private fun wholeInt(value: Any?): Int? = wholeLong(value)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

private fun fraction(value: Any?): Float? {
    val d = (value as? Number)?.toDouble() ?: return null
    return if (d.isFinite() && d in 0.0..1.0) d.toFloat() else null
}

// Which stage today's count shows: the same rule as stageFor in the frame player. A limit below 1 counts as 1.
fun Listing.stageAt(count: Int, limit: Int): Int {
    val l = limit.coerceAtLeast(1)
    if (count >= l) return stages.lastIndex
    val f = count.toFloat() / l
    var stage = 0
    for (i in stages.indices) if (stages[i] <= f) stage = i
    return stage
}

data class MarketCollection(val id: String, val label: String, val order: Int)

// maxWaiting and maxPerDay: the submit limits the server applies, for the line that says one was reached
data class MarketConfig(
    val collections: List<MarketCollection>,
    val termsVersion: Int,
    val maxWaiting: Int = DEFAULT_MAX_WAITING,
    val maxPerDay: Int = DEFAULT_MAX_PER_DAY,
)

// The server's defaults (functions/src/market.ts) when config/market has no good value
const val DEFAULT_MAX_WAITING = 3
const val DEFAULT_MAX_PER_DAY = 10

// config/market. Its collections are the tray's sections, top to bottom by order (Trending, Animals, ...); the
// admin portal makes them and puts listings in them through `sets`. A collection that isn't complete, repeats an id
// or takes the All chip's or the rest's id is dropped; no document is no collections.
fun parseMarketConfig(data: Map<String, Any?>?): MarketConfig {
    if (data == null) return MarketConfig(emptyList(), 0)
    val seen = HashSet<String>()
    val collections = (data["collections"] as? List<*>).orEmpty().mapNotNull { raw ->
        val item = raw as? Map<*, *> ?: return@mapNotNull null
        val id = item["id"] as? String ?: return@mapNotNull null
        // A section heading is one short line; a longer label from the portal is cut, not shown whole
        val label = (item["label"] as? String)?.trim()?.take(MAX_COLLECTION_LABEL) ?: return@mapNotNull null
        val order = wholeInt(item["order"]) ?: return@mapNotNull null
        if (id.isBlank() || label.isBlank() || id == ALL || id == REST || !seen.add(id)) null else MarketCollection(id, label, order)
    }.sortedBy { it.order }
    return MarketConfig(
        collections,
        wholeInt(data["termsVersion"]) ?: 0,
        maxWaiting = wholeInt(data["maxWaiting"])?.takeIf { it > 0 } ?: DEFAULT_MAX_WAITING,
        maxPerDay = wholeInt(data["maxPerDay"])?.takeIf { it > 0 } ?: DEFAULT_MAX_PER_DAY,
    )
}

const val ALL = "all"
const val MAX_COLLECTION_LABEL = 40
// The section of listings in no collection
const val REST = "rest"

// The chips across the market: everything or one style (a KitStyle's name). Hidden creators never show. Order is kept.
fun filterListings(listings: List<Listing>, chip: String, hidden: Set<String>): List<Listing> =
    listings.filter { listing -> listing.creator !in hidden && (chip == ALL || listing.style.name == chip) }

// The styles to offer as chips: only those some listing has, in the app's own order
fun stylesIn(listings: List<Listing>): List<KitStyle> = KitStyle.entries.filter { style -> listings.any { it.style == style } }

// A titled group of tiles in the tray. A listing shows in every collection it's in; label null is the one plain
// group when there are no collections.
data class MarketSection(val id: String, val label: String?, val listings: List<Listing>)

// The tray, top to bottom: each collection with listings (in collection order), then the listings in none of
// them. With no collection holding anything, one plain group of everything.
// Shelves keep the admin's order (rank, then newest: `curated`, the query's order), as curated shelves in app stores do;
// the sort orders the rest
fun sectionsOf(
    listings: List<Listing>,
    collections: List<MarketCollection>,
    curated: List<Listing> = listings,
): List<MarketSection> {
    val shelves = collections.mapNotNull { c ->
        curated.filter { c.id in it.sets }.takeIf { it.isNotEmpty() }?.let { MarketSection(c.id, c.label, it) }
    }
    if (shelves.isEmpty()) return if (listings.isEmpty()) emptyList() else listOf(MarketSection(REST, null, listings))
    val shown = shelves.flatMapTo(HashSet()) { section -> section.listings.map { it.id } }
    val rest = listings.filter { it.id !in shown }
    return if (rest.isEmpty()) shelves else shelves + MarketSection(REST, MORE_LABEL, rest)
}

val MORE_LABEL: String get() = str(R.string.listing_more_scenes)

object Handles {
    val PATTERN = Regex("[a-z0-9_.]{3,20}")

    // What the user typed as it would be stored: trimmed and lowercase, or null if it can't be a handle
    fun normalize(input: String): String? = input.trim().lowercase(Locale.ROOT).takeIf { PATTERN.matches(it) }
}
