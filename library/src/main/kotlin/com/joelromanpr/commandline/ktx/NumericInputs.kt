/*
 * Copyright (C) 2025 joelromanpr (Joel Roman)
 *
 * Licensed under the MIT License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://opensource.org/licenses/MIT
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.joelromanpr.commandline.ktx

import java.math.BigDecimal
import java.math.BigInteger

/** Convert whole JSON numbers without truncation, saturation, or a decimal string round trip. */
internal fun exactLong(raw: Any): Long? = try {
    when (raw) {
        is Byte, is Short, is Int, is Long -> (raw as Number).toLong()
        is BigInteger -> raw.longValueExact()
        is BigDecimal -> raw.longValueExact()
        is Float, is Double -> {
            val number = (raw as Number).toDouble()
            // Long.MAX_VALUE rounds up to 2^63 as a Double, so the upper bound is exclusive.
            val lower = Long.MIN_VALUE.toDouble()
            if (number >= lower && number < -lower && number % 1.0 == 0.0) number.toLong() else null
        }
        else -> null
    }
} catch (_: ArithmeticException) {
    null
}

/** Preserve decimal precision and scale. Floating-point inputs use their decimal representation. */
internal fun decimalNumber(raw: Any): BigDecimal? = when (raw) {
    is BigDecimal -> raw
    is BigInteger -> raw.toBigDecimal()
    is Byte, is Short, is Int, is Long -> BigDecimal.valueOf((raw as Number).toLong())
    is Float, is Double -> raw.toString().toBigDecimalOrNull()
    else -> null
}

// Use the shortest round-tripping decimal so Float.MAX_VALUE.toString() is valid input.
internal val floatLimit: BigDecimal = Float.MAX_VALUE.toString().toBigDecimal()

/** Check the advertised bounds before narrowing, since overflow may round to Float.MAX_VALUE. */
internal fun finiteFloat(raw: Any): Float? = when (raw) {
    is Float -> raw.takeIf { it.isFinite() }
    is Double -> raw.takeIf { kotlin.math.abs(it) <= floatLimit.toDouble() }?.toFloat()
    else -> decimalNumber(raw)?.takeIf { it.abs() <= floatLimit }?.toFloat()
}

internal fun parseFloat(text: String): Float? =
    text.toBigDecimalOrNull()?.takeIf { it.abs() <= floatLimit }?.let { text.toFloatOrNull() }
