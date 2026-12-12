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
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class NumericInputsTest {
    data class Numbers(
        @Option(longName = "count", default = "4294967296") var count: Long = 0,
        @Option(longName = "ratio", default = "-0.25") var ratio: Float = 0f,
        @Option(longName = "amount", default = "12345678901234567890.00100") var amount: BigDecimal = BigDecimal.ZERO
    )

    data class Positionals(
        @Value(index = 0) var count: Long = 0,
        @Value(index = 1) var ratio: Float = 0f,
        @Value(index = 2) var amount: BigDecimal = BigDecimal.ZERO
    )

    @Test
    fun `annotation defaults retain numeric type and decimal scale on both paths`() {
        val expected = Numbers(4294967296L, -0.25f, BigDecimal("12345678901234567890.00100"))
        for (result in listOf(
            Parser.Default.parseArguments<Numbers>(emptyArray()),
            Parser.Default.parseStructured<Numbers>(emptyMap())
        )) {
            val parsed = assertIs<ParserResult.Parsed<Numbers>>(result)
            assertEquals(expected, parsed.value)
            assertEquals(ValueSource.ANNOTATION_DEFAULT, parsed.sources["amount"])
        }
    }

    @Test
    fun `negative options and positionals support long float and exact decimal values`() {
        val tokens = arrayOf("-9223372036854775808", "-1.25", "-12345678901234567890.00000000001")
        val expected = Numbers(Long.MIN_VALUE, -1.25f, BigDecimal(tokens[2]))
        val options = arrayOf("--count", tokens[0], "--ratio", tokens[1], "--amount", tokens[2])
        assertEquals(expected, Parser.Default.parseArguments<Numbers>(options).getOrThrow())
        val positional = Positionals(expected.count, expected.ratio, expected.amount)
        assertEquals(positional, Parser.Default.parseArguments<Positionals>(tokens).getOrThrow())
        val fields = mapOf("count" to Long.MIN_VALUE.toDouble(), "ratio" to -1.25, "amount" to expected.amount)
        assertEquals(positional, Parser.Default.parseStructured<Positionals>(fields).getOrThrow())
    }

    @Test
    fun `structured long accepts exact whole values through the signed boundaries`() {
        val examples = listOf(
            1.toByte() to 1L, 2.toShort() to 2L, 3 to 3L, Long.MAX_VALUE to Long.MAX_VALUE,
            4.0f to 4L, -0.0 to 0L, BigInteger("9223372036854775807") to Long.MAX_VALUE,
            BigDecimal("-9223372036854775808.000") to Long.MIN_VALUE,
            Long.MIN_VALUE.toFloat() to Long.MIN_VALUE,
            Math.nextDown(Long.MAX_VALUE.toDouble()) to 9223372036854774784L
        )
        for ((raw, expected) in examples) {
            val result = Parser.Default.parseStructured<Numbers>(mapOf("count" to raw))
            assertEquals(expected, result.getOrThrow().count, "Input $raw")
        }
    }

    @Test
    fun `structured decimals preserve large integers scale and finite fractional input`() {
        val examples = listOf(
            BigInteger("9007199254740993") to BigDecimal("9007199254740993"),
            Long.MAX_VALUE to BigDecimal("9223372036854775807"),
            BigDecimal("1.00000000000000000010") to BigDecimal("1.00000000000000000010"),
            BigDecimal("1E+5000") to BigDecimal("1E+5000"),
            0.1f to BigDecimal("0.1"), 0.1 to BigDecimal("0.1")
        )
        for ((raw, expected) in examples) {
            val result = Parser.Default.parseStructured<Numbers>(mapOf("amount" to raw))
            assertEquals(expected, result.getOrThrow().amount, "Input $raw")
        }
    }

    @Test
    fun `float limits apply before rounding on both paths`() {
        val bound = Float.MAX_VALUE.toString().toDouble()
        val roundTrip = Parser.Default.parseArguments<Numbers>(arrayOf("--ratio", Float.MAX_VALUE.toString()))
        assertEquals(Float.MAX_VALUE, roundTrip.getOrThrow().ratio)
        for (n in listOf(bound, -bound)) {
            val input = Parser.Default.parseStructured<Numbers>(mapOf("ratio" to n))
            assertEquals(n.toFloat(), input.getOrThrow().ratio)
            val cli = Parser.Default.parseArguments<Numbers>(arrayOf("--ratio", n.toString()))
            assertEquals(n.toFloat(), cli.getOrThrow().ratio)
        }
        for (n in listOf(Math.nextUp(bound), Math.nextDown(-bound))) {
            assertIs<ParserResult.NotParsed<*>>(Parser.Default.parseStructured<Numbers>(mapOf("ratio" to n)))
            assertIs<ParserResult.NotParsed<*>>(Parser.Default.parseArguments<Numbers>(arrayOf("--ratio", n.toString())))
        }
    }

    @Test
    fun `structured input rejects strings fractions for longs nonfinite values and overflow`() {
        val invalid = mapOf(
            "count" to listOf(
                "1", 0.5, -0.25f, BigDecimal("1.00000000000000000001"), Double.NaN, Float.POSITIVE_INFINITY,
                Long.MAX_VALUE.toDouble(), Long.MAX_VALUE.toFloat(), Math.nextDown(Long.MIN_VALUE.toDouble()),
                BigInteger("9223372036854775808"), BigDecimal("-9223372036854775809")
            ),
            "ratio" to listOf("1.5", Float.NaN, Double.NEGATIVE_INFINITY, Double.MAX_VALUE, BigDecimal("1E+100")),
            "amount" to listOf("1.00", Double.NaN, Float.POSITIVE_INFINITY)
        )
        for ((field, values) in invalid) {
            for (raw in values) {
                val result = Parser.Default.parseStructured<Numbers>(mapOf(field to raw))
                val errors = assertIs<ParserResult.NotParsed<Numbers>>(result, "$field = $raw").errors
                assertEquals(field, assertIs<ParseError.InvalidType>(errors.single()).field)
            }
        }
    }

    @Test
    fun `bad numeric arguments and invalid defaults fail without falling back`() {
        for (arg in listOf("--count=9223372036854775808", "--count=1.25", "--ratio=1e100", "--amount=NaN")) {
            val result = Parser.Default.parseArguments<Numbers>(arrayOf(arg))
            val errors = assertIs<ParserResult.NotParsed<Numbers>>(result, arg).errors
            assertIs<ParseError.InvalidType>(errors.single())
        }
        data class BadLong(@Option(longName = "count", default = "9223372036854775808") var count: Long = 0)
        data class BadFloat(@Option(longName = "ratio", default = "1e100") var ratio: Float = 0f)
        data class BadDecimal(@Option(longName = "amount", default = "NaN") var amount: BigDecimal = BigDecimal.ZERO)
        for (clazz in listOf(BadLong::class, BadFloat::class, BadDecimal::class)) {
            val result = Parser.Default.parseStructured(clazz, emptyMap())
            val errors = assertIs<ParserResult.NotParsed<*>>(result).errors
            assertEquals("schema", assertIs<ParseError.ValidationFailed>(errors.single()).field)
        }
    }

    @Test
    fun `option and positional schemas expose long and float bounds without restricting decimals`() {
        for (spec in listOf(Parser.Default.describe<Numbers>(), Parser.Default.describe<Positionals>())) {
            val fields = assertIs<Map<*, *>>(spec.toJsonSchema()["properties"])
            val count = assertIs<Map<*, *>>(fields["count"])
            assertEquals("integer", count["type"])
            assertEquals(Long.MIN_VALUE, count["minimum"])
            assertEquals(Long.MAX_VALUE, count["maximum"])
            val ratio = assertIs<Map<*, *>>(fields["ratio"])
            assertEquals("number", ratio["type"])
            assertEquals(-Float.MAX_VALUE.toString().toDouble(), ratio["minimum"])
            assertEquals(Float.MAX_VALUE.toString().toDouble(), ratio["maximum"])
            val amount = assertIs<Map<*, *>>(fields["amount"])
            assertEquals("number", amount["type"])
            assertFalse("minimum" in amount)
            assertFalse("maximum" in amount)
        }
    }
}
