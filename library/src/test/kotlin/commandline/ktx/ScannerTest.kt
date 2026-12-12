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
import com.joelromanpr.commandline.ktx.converters.TypeConverter
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs

class ScannerTest {
    data class Credentials(
        @Option(shortName = 't', longName = "token", sensitive = true) var token: String = "",
        @Option(shortName = 'v', longName = "verbose") var verbose: Boolean = false,
        @Value(index = 0) var literal: String = ""
    )

    @Test
    fun `an ambiguous sensitive token stays rejected without leaking through diagnostics`() {
        for (secret in listOf("-private-data", "--private-data=abc")) {
            val result = Parser.Default.parseArguments<Credentials>(arrayOf("--token", secret, "--typo"))
            val errors = assertIs<ParserResult.NotParsed<Credentials>>(result).errors
            assertEquals(listOf("MISSING_VALUE", "UNKNOWN_OPTION", "UNKNOWN_OPTION"), errors.map { it.code })
            assertEquals(listOf(0, 1, 2), errors.map { it.tokenIndex })
            val masked = assertIs<ParseError.UnknownOption>(errors[1])
            assertEquals("<redacted>", masked.option)
            assertEquals("<redacted>", masked.field)
            assertEquals("--typo", errors.last().field)
            assertFalse("private-data" in result.toString())
            assertFalse(errors.any { "private-data" in it.message })
            val failure = assertFailsWith<IllegalArgumentException> { result.getOrThrow() }
            assertFalse("private-data" in failure.message.orEmpty())
        }
    }

    @Test
    fun `sensitive options preserve known flags the terminator and explicit dash values`() {
        val cases = listOf(
            arrayOf("-t"),
            arrayOf("-t", "-v"),
            arrayOf("-t", "--verbose=false"),
            arrayOf("-t", "--", "--literal")
        )
        for (args in cases) {
            val result = Parser.Default.parseArguments<Credentials>(args)
            val error = assertIs<ParserResult.NotParsed<Credentials>>(result).errors.single()
            assertIs<ParseError.MissingValue>(error)
            assertEquals(0, error.tokenIndex)
        }
        val result = Parser.Default.parseArguments<Credentials>(arrayOf("--token=-private-data"))
        assertEquals("-private-data", result.getOrThrow().token)
    }

    @Test
    fun `negative integer overflow belongs to the named or positional input`() {
        data class Count(@Option(longName = "count", required = true) var count: Int = 0)
        data class Offset(@Value(index = 0, required = true) var offset: Int = 0)

        for (value in listOf("-2147483649", "-999999999999999999999999")) {
            val named = Parser.Default.parseArguments<Count>(arrayOf("--count", value))
            val positional = Parser.Default.parseArguments<Offset>(arrayOf(value))
            for ((result, field) in listOf(named to "count", positional to "offset")) {
                val error = assertIs<ParserResult.NotParsed<*>>(result).errors.single()
                assertIs<ParseError.InvalidType>(error)
                assertEquals(field, error.field)
                assertEquals(0, error.tokenIndex)
            }
        }
    }

    @Test
    fun `custom Boolean converters consume an explicit value in either form`() {
        data class Options(@Option(longName = "enabled") var enabled: Boolean = false)
        val parser = Parser(mapOf(Boolean::class to object : TypeConverter<Boolean> {
            override fun convert(value: String): Boolean = when (value) {
                "yes" -> true
                "no" -> false
                else -> error("expected yes or no")
            }
        }))

        for ((text, expected) in listOf("yes" to true, "no" to false)) {
            val spaced = parser.parseArguments<Options>(arrayOf("--enabled", text))
            val attached = parser.parseArguments<Options>(arrayOf("--enabled=$text"))
            assertEquals(expected, spaced.getOrThrow().enabled)
            assertEquals(expected, attached.getOrThrow().enabled)
        }
        val missing = parser.parseArguments<Options>(arrayOf("--enabled"))
        assertIs<ParseError.MissingValue>(assertIs<ParserResult.NotParsed<Options>>(missing).errors.single())
    }
}
