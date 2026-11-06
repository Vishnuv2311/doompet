package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

// What one pack costs on Play, in millionths of its currency (Play's priceAmountMicros)
data class PackPrice(val credits: Int, val micros: Long)

// The pack that costs least a credit, only when it's at least 5% below every other one. One pack, or a tie, has none,
// and neither does a list with a pack Play gave no price for.
fun bestValueIndex(prices: List<PackPrice>): Int? {
    if (prices.size < 2 || prices.any { it.credits <= 0 || it.micros <= 0 }) return null
    // a/ca against b/cb, cross-multiplied so no rounding decides it
    fun clearlyBelow(a: PackPrice, b: PackPrice) = a.micros * b.credits * 100 <= b.micros * a.credits * 95
    val best = prices.indices.minBy { prices[it].micros.toDouble() / prices[it].credits }
    return best.takeIf { prices.indices.all { it == best || clearlyBelow(prices[best], prices[it]) } }
}

// "₹96 a credit". Whole units from 10 up; below that, the currency's own digits ("$1.00"). Digits are always Latin.
// Null when there's nothing honest to show: no price, no credits, or a currency this phone doesn't know.
fun rateText(micros: Long, credits: Int, currencyCode: String, locale: Locale): String? {
    if (micros <= 0 || credits <= 0) return null
    val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull() ?: return null
    val own = currency.defaultFractionDigits.coerceAtLeast(0)
    // Rounded first, so 9.996 counts as the 10.00 it would show
    val rate = BigDecimal.valueOf(micros).divide(BigDecimal.valueOf(credits * 1_000_000L), own, RoundingMode.HALF_EVEN)
    val digits = if (rate >= BigDecimal.TEN) 0 else own
    val latin = runCatching { Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build() }.getOrDefault(locale)
    val format = NumberFormat.getCurrencyInstance(latin).apply {
        this.currency = currency
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return str(R.string.pack_rates_a_credit, format.format(rate))
}
