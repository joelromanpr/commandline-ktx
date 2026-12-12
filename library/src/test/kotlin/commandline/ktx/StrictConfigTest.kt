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

import com.joelromanpr.commandline.ktx.annotations.ConfigFile
import com.joelromanpr.commandline.ktx.annotations.EnvVar
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val TEST_CONFIG = "build/test-inputs/strict-config.properties"

class StrictConfigTest {
    @ConfigFile(TEST_CONFIG, strict = true)
    data class Strict(
        @Option(shortName = 's', longName = "source-name", default = "fallback")
        @EnvVar("COMMANDLINE_KTX_TEST_SOURCE") var source: String = "",
        @Option(shortName = 'x') var extra: String = "unset"
    )

    @ConfigFile(TEST_CONFIG)
    data class Lenient(@Option(longName = "source-name", default = "fallback") var source: String = "")

    private fun withConfig(contents: String?, test: () -> Unit) {
        val path = Path.of(TEST_CONFIG)
        Files.createDirectories(path.parent)
        if (contents == null) check(Files.notExists(path))
        else Files.writeString(path, contents, StandardOpenOption.CREATE_NEW)
        try {
            test()
        } finally {
            if (contents != null) Files.delete(path)
        }
    }

    @Test
    fun `strict reports each invalid line even when CLI overrides the duplicated key`() {
        val contents = """
            # comment
            source-name = private-first

            private-malformed
            =private-empty
            s=private-alias
            source-name=private-second
        """.trimIndent()
        withConfig(contents) {
            val result = Parser.Default.parseArguments<Strict>(arrayOf("--source-name=cli"))
            val errors = assertIs<ParserResult.NotParsed<Strict>>(result).errors
            assertEquals(4, errors.size)
            listOf("Expected", "Empty", "Unknown", "Duplicate").forEachIndexed { index, issue ->
                val error = assertIs<ParseError.ValidationFailed>(errors[index])
                assertEquals("config", error.field)
                assertTrue(issue in error.reason && "line ${index + 4}" in error.reason)
                assertFalse("private" in error.message)
            }
            assertFalse("private" in result.toString())
            val structured = Parser.Default.parseStructured<Strict>(emptyMap())
            assertEquals(Strict(source = "fallback"), structured.getOrThrow())
        }
    }

    @Test
    fun `relative configuration preserves literal equals empty values and priority`() {
        withConfig("  # comment\n  source-name = left=right#literal  \n x = ") {
            val configured = assertIs<ParserResult.Parsed<Strict>>(Parser.Default.parseArguments<Strict>(emptyArray()))
            assertEquals(Strict("left=right#literal", ""), configured.value)
            assertEquals(ValueSource.CONFIG, configured.sources["source"])
            val cli = assertIs<ParserResult.Parsed<Strict>>(Parser.Default.parseArguments<Strict>(arrayOf("-s", "cli")))
            assertEquals(Strict("cli", ""), cli.value)
            assertEquals(ValueSource.CLI, cli.sources["source"])
        }
    }

    @Test
    fun `the default mode ignores malformed and unknown lines and uses the last value`() {
        withConfig("source-name=first\nmalformed\n=empty\nunknown=ignored\n source-name = last=value ") {
            assertEquals("last=value", Parser.Default.parseArguments<Lenient>(emptyArray()).getOrThrow().source)
        }
    }

    @Test
    fun `missing configuration still allows lower priority sources in both modes`() = withConfig(null) {
        assertEquals("from-env", Parser.Default.parseArguments<Strict>(emptyArray()).getOrThrow().source)
        assertEquals("fallback", Parser.Default.parseArguments<Lenient>(emptyArray()).getOrThrow().source)
    }
}
