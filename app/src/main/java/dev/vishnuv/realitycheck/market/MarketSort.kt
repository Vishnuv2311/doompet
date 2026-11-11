package dev.vishnuv.realitycheck.market

import androidx.annotation.StringRes
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import java.text.Collator
import java.util.Locale
import kotlin.math.pow

// How the market orders its scenes. HOT is where it opens.
enum class MarketSort(@StringRes val label: Int, @StringRes val line: Int) {
    HOT(R.string.market_sort_hot, R.string.market_sort_hot_line),
    TRENDING(R.string.market_sort_trending, R.string.market_sort_trending_line),
    POPULAR(R.string.market_sort_popular, R.string.market_sort_popular_line),
    NAME(R.string.market_sort_name, R.string.market_sort_name_line),
}

// The sort for a visit to the market. MainActivity counts each time the market is opened; a new count opens on Hot,
// and the same one (a rotation, or back from a page opened from the market) keeps the sort it had. lastVisit is null
// before the first.
fun sortForVisit(lastVisit: Int?, visit: Int, current: MarketSort): MarketSort =
    if (lastVisit == visit) current else MarketSort.HOT

// This week's uses against last week's, each plus 10 so a scene with a handful of uses can't jump to the top
fun Listing.trend(): Double = (week + 10).toDouble() / (lastWeek + 10)

// A new scene starts on Hot as if it had NEW_HOT uses just now, halving every two days as the server's hot does, so
// people see it before anyone has used it (as Reddit's and Product Hunt's front pages do)
private const val NEW_HOT = 10.0
private const val HOT_HALF_LIFE_MS = 2.0 * 24 * 60 * 60 * 1000

fun Listing.hotNow(now: Long): Double = hot + NEW_HOT * 0.5.pow((now - publishedAt).coerceAtLeast(0) / HOT_HALF_LIFE_MS)

// The sort is stable, so a tie keeps the order the query gave (rank, then newest first).
fun sortListings(
    listings: List<Listing>,
    sort: MarketSort,
    collator: Collator = Collator.getInstance().apply { strength = Collator.PRIMARY },
    now: Long = System.currentTimeMillis(),
): List<Listing> = when (sort) {
    MarketSort.HOT -> listings.sortedByDescending { it.hotNow(now) }
    MarketSort.TRENDING -> listings.sortedWith(compareByDescending<Listing> { it.trend() }.thenByDescending { it.week })
    MarketSort.POPULAR -> listings.sortedByDescending { it.uses }
    MarketSort.NAME -> listings.sortedWith { a, b -> collator.compare(a.name, b.name) }
}

// The small pill on a tile
data class TileLabel(val kind: Kind, val text: String) {
    enum class Kind { HOT, TREND, COUNT, NEW }
}

private const val MIN_COUNT_SHOWN = 50L
private const val MIN_TREND = 1.2
private const val MIN_TREND_WEEK = 10L
private const val HOT_TOP = 3
private const val NEW_MS = 7L * 24 * 60 * 60 * 1000

// One label at most per listing, by listing id. `sorted` is already in `sort`'s order, so "top 3" under HOT is the
// first three in the list that have any heat. Name shows no labels. A listing with no other label is New for a week.
fun tileLabels(sorted: List<Listing>, sort: MarketSort, now: Long): Map<String, TileLabel> {
    if (sort == MarketSort.NAME) return emptyMap()
    val hotIds = if (sort == MarketSort.HOT) sorted.filter { it.hot > 0 }.take(HOT_TOP).mapTo(HashSet()) { it.id } else emptySet()
    val out = HashMap<String, TileLabel>()
    for (l in sorted) {
        val label = when {
            sort == MarketSort.POPULAR && l.uses >= MIN_COUNT_SHOWN -> TileLabel(TileLabel.Kind.COUNT, compactCount(l.uses))
            sort == MarketSort.TRENDING && l.trend() >= MIN_TREND && l.week >= MIN_TREND_WEEK ->
                TileLabel(TileLabel.Kind.TREND, str(R.string.market_label_trend, String.format(Locale.ROOT, "%.1f", l.trend())))
            l.id in hotIds -> TileLabel(TileLabel.Kind.HOT, str(R.string.market_label_hot))
            now - l.publishedAt < NEW_MS -> TileLabel(TileLabel.Kind.NEW, str(R.string.market_label_new))
            else -> null
        }
        if (label != null) out[l.id] = label
    }
    return out
}

// 999, 1K, 2.4K, 12K, 1.2M. Cut, never rounded up, so a count is never more than it is. The K and M are in
// strings_market.xml.
fun compactCount(n: Long): String = when {
    n < 1_000 -> n.toString()
    n < 10_000 -> str(R.string.market_count_thousands, oneDecimal(n / 100))
    n < 1_000_000 -> str(R.string.market_count_thousands, (n / 1_000).toString())
    else -> str(R.string.market_count_millions, oneDecimal(n / 100_000))
}

// tenths: the number in tenths of its unit, so 24 is "2.4" and 10 is "1"
private fun oneDecimal(tenths: Long) =
    if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
