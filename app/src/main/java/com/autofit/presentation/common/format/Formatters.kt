package com.autofit.presentation.common.format

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

// Pure Kotlin (no Android) so these get plain-JVM tests. Locale.US everywhere: output must not
// change with the device language (decimal comma, digit shapes).

/**
 * "1 day" / "2 days". Locale-independent (no resource plurals, no NumberFormat): the app is English-only and
 * tests must not depend on the device language.
 */
fun plural(count: Int, one: String, other: String): String = "$count ${if (count == 1) one else other}"

/** "84.0", "28.75": one decimal minimum, two only when the value really needs them. */
fun formatKg(value: Double): String {
    val twoDp = (value * 100).roundToLong() / 100.0
    val oneDp = String.format(Locale.US, "%.1f", twoDp)
    return if (abs(oneDp.toDouble() - twoDp) < 1e-9) oneDp else String.format(Locale.US, "%.2f", twoDp)
}

fun formatKg(value: Float): String = formatKg(value.toDouble())

/** "+1.7%", "-1.5%", "0.0%" (zero carries no sign). */
fun formatSignedPercent(value: Double): String = signedOneDecimal(value) + "%"

/** "+0.5", "-1.5", "0.0" (zero carries no sign). */
fun formatSignedDelta(value: Double): String = signedOneDecimal(value)

private fun signedOneDecimal(value: Double): String {
    // Round first so -0.04 reads "0.0", never "-0.0".
    val tenths = (value * 10).roundToLong()
    val text = String.format(Locale.US, "%.1f", abs(tenths) / 10.0)
    return when {
        tenths > 0 -> "+$text"
        tenths < 0 -> "-$text"
        else -> text
    }
}

/** "2,340". Rounds half up (999.5 -> "1,000") with thousands separators. */
fun formatVolume(value: Double): String =
    String.format(Locale.US, "%,d", floor(value + 0.5).toLong())

fun formatVolume(value: Float): String = formatVolume(value.toDouble())
