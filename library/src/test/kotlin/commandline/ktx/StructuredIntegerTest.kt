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

import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class StructuredIntegerTest {
    data class Count(@Option(longName = "count") var count: Int = 0)

    @Test
    fun `integer fields accept whole numbers without losing precision`() {
        val examples = listOf(
            2.toByte() to 2, 2.toShort() to 2, 2 to 2, 2L to 2, 2.0 to 2, 2.0f to 2,
            -0.0 to 0, Int.MIN_VALUE.toFloat() to Int.MIN_VALUE, Int.MAX_VALUE.toDouble() to Int.MAX_VALUE,
            BigDecimal("2.000") to 2, BigDecimal("2E3") to 2000,
            BigInteger("-2147483648") to Int.MIN_VALUE, BigDecimal("2147483647.0") to Int.MAX_VALUE
        )
        for ((raw, expected) in examples) {
            val result = Parser.Default.parseStructured<Count>(mapOf("count" to raw))
            assertEquals(expected, assertIs<ParserResult.Parsed<Count>>(result, "Input $raw").value.count)
        }
    }

    @Test
    fun `integer fields reject fractions nonfinite values overflow and numeric strings`() {
        val invalid = listOf(
            "2", 2.5, -0.25f, Double.NaN, Double.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY,
            2147483648L, -2147483649.0, Int.MAX_VALUE.toFloat(), BigInteger("18446744073709551616"),
            BigDecimal("2147483648"), BigDecimal("2.0000000000000000001")
        )
        for (raw in invalid) {
            val result = Parser.Default.parseStructured<Count>(mapOf("count" to raw))
            val errors = assertIs<ParserResult.NotParsed<Count>>(result, "Input $raw").errors
            assertEquals("count", assertIs<ParseError.InvalidType>(errors.single()).field)
        }
    }

    @Test
    fun `positional range checks apply after exact integer conversion`() {
        data class Input(@Value(index = 0) @Range(min = 1, max = 2) var count: Int = 0)

        val accepted = Parser.Default.parseStructured<Input>(mapOf("count" to BigDecimal("2.00")))
        assertEquals(2, assertIs<ParserResult.Parsed<Input>>(accepted).value.count)
        val rejected = Parser.Default.parseStructured<Input>(mapOf("count" to 3.0))
        val errors = assertIs<ParserResult.NotParsed<Input>>(rejected).errors
        assertEquals("count", assertIs<ParseError.ValidationFailed>(errors.single()).field)
    }
}
