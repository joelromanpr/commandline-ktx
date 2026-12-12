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
import com.joelromanpr.commandline.ktx.annotations.OptionGroup
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val GROUP_CONFIG = "build/test-inputs/exclusive-group.properties"

class GroupPrecedenceTest {
    @ConfigFile(GROUP_CONFIG)
    @OptionGroup("source", required = true)
    data class Input(
        @Option(longName = "backup", default = "local", group = "source") var backup: String? = null,
        @Option(longName = "url", group = "source") @EnvVar("COMMANDLINE_KTX_TEST_SOURCE")
        var address: String? = null,
        @Option(longName = "id", group = "source") var id: Int? = null,
        @Value(index = 0, group = "source") var file: String? = null,
        @Option(longName = "format", default = "csv") var format: String = ""
    )

    private fun withConfig(contents: String, test: () -> Unit) {
        val config = File(GROUP_CONFIG)
        config.parentFile.mkdirs()
        Files.writeString(config.toPath(), contents, StandardOpenOption.CREATE_NEW)
        try {
            test()
        } finally {
            config.delete()
        }
    }

    @Test
    fun `config wins across members and CLI overrides the entire group`() = withConfig("id=42") {
        val configured = assertIs<ParserResult.Parsed<Input>>(Parser.Default.parseArguments<Input>(emptyArray()))
        assertEquals(Input(id = 42, format = "csv"), configured.value)
        assertEquals(mapOf("id" to ValueSource.CONFIG, "format" to ValueSource.ANNOTATION_DEFAULT), configured.sources)

        val named = assertIs<ParserResult.Parsed<Input>>(Parser.Default.parseArguments<Input>(arrayOf("--url=cli")))
        assertEquals(Input(address = "cli", format = "csv"), named.value)
        assertEquals(ValueSource.CLI, named.sources["address"])
        val positional = assertIs<ParserResult.Parsed<Input>>(Parser.Default.parseArguments<Input>(arrayOf("file.txt")))
        assertEquals(Input(file = "file.txt", format = "csv"), positional.value)
        assertEquals(ValueSource.CLI, positional.sources["file"])
    }

    @Test
    fun `environment wins over defaults while structured input ignores ambient sources`() = withConfig("format=json") {
        val cli = assertIs<ParserResult.Parsed<Input>>(Parser.Default.parseArguments<Input>(emptyArray()))
        assertEquals(Input(address = "from-env", format = "json"), cli.value)
        assertEquals(ValueSource.ENVIRONMENT, cli.sources["address"])
        val structured = assertIs<ParserResult.Parsed<Input>>(Parser.Default.parseStructured<Input>(emptyMap()))
        assertEquals(Input(backup = "local", format = "csv"), structured.value)
        assertEquals(ValueSource.ANNOTATION_DEFAULT, structured.sources["backup"])
    }

    @Test
    fun `conflicts at the winning priority are rejected`() = withConfig("id=2\nurl=second") {
        val result = assertIs<ParserResult.NotParsed<Input>>(Parser.Default.parseArguments<Input>(emptyArray()))
        assertEquals("source", assertIs<ParseError.ValidationFailed>(result.errors.single()).field)
    }

    @Test
    fun `invalid input does not silently select a lower priority group member`() = withConfig("id=invalid") {
        for (args in listOf(emptyArray(), arrayOf("--id=bad"))) {
            val errors = assertIs<ParserResult.NotParsed<Input>>(Parser.Default.parseArguments<Input>(args)).errors
            assertEquals(listOf("INVALID_TYPE", "MISSING_REQUIRED"), errors.map { it.code })
            assertEquals(listOf("id", "source"), errors.map { it.field })
        }
        assertTrue(Parser.Default.parseArguments<Input>(arrayOf("file.txt")).isSuccess())
    }

    @Test
    fun `exclusive groups reject multiple mandatory members during description and parsing`() {
        @OptionGroup("source")
        data class Named(
            @Option(longName = "file", required = true, group = "source") var file: String = "",
            @Option(longName = "url", required = true, group = "source") var url: String = ""
        )
        @OptionGroup("source", required = true)
        data class Mixed(
            @Value(index = 0, required = true, group = "source") var file: String = "",
            @Option(longName = "url", required = true, group = "source") var url: String = ""
        )
        for (type in listOf(Named::class, Mixed::class)) {
            assertFailsWith<IllegalArgumentException> { Parser.Default.describe(type) }
            for (result in listOf(Parser.Default.parseArguments(type, emptyArray()), Parser.Default.parseStructured(type, emptyMap()))) {
                val error = assertIs<ParserResult.NotParsed<*>>(result).errors.single()
                assertEquals("schema", assertIs<ParseError.ValidationFailed>(error).field)
                assertTrue(error.message.contains("source"))
            }
        }
    }
}
