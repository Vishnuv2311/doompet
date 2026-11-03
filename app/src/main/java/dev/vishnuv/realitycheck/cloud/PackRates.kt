package dev.vishnuv.realitycheck.cloud

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

// What one pack costs on Play, in millionths of its currency (Play's priceAmountMicros)
data class PackPrice(val credits: Int, val micros: Long)

// The pack that costs least a credit, only when it's at least 5% below every other one. One pack, or a tie, has none.
fun bestValueIndex(prices: List<PackPrice>): Int? {
    if (prices.size < 2 || prices.any { it.credits <= 0 }) return null
    // a/ca against b/cb, cross-multiplied so no rounding decides it
    fun clearlyBelow(a: PackPrice, b: PackPrice) = a.micros * b.credits * 100 <= b.micros * a.credits * 95
    val best = prices.indices.minBy { prices[it].micros.toDouble() / prices[it].credits }
    return best.takeIf { prices.indices.all { it == best || clearlyBelow(prices[best], prices[it]) } }
}

// "₹96 a credit". Whole units from 10 up; below that, the currency's own digits ("$1.00").
fun rateText(micros: Long, credits: Int, currencyCode: String, locale: Locale): String {
    val rate = micros / 1_000_000.0 / credits
    val currency = Currency.getInstance(currencyCode)
    val format = NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = currency
        val digits = if (rate >= 10) 0 else currency.defaultFractionDigits.coerceAtLeast(0)
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return "${format.format(rate)} a credit"
}
