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
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.converters.TypeConverter
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private data class HiddenCommand(@Value(index = 0) val file: String)

class ImmutableInputTest {
    @Test
    fun `inaccessible commands fail before a schema can be advertised`() {
        assertFailsWith<IllegalArgumentException> { Parser.Default.describe<HiddenCommand>() }
        val result = Parser.Default.parseArguments<HiddenCommand>(arrayOf("file"))
        assertEquals("schema", assertIs<ParserResult.NotParsed<*>>(result).errors.single().field)
    }

    enum class Format { CSV, JSON }

    data class Export(
        @Option(longName = "batch-size", shortName = 'b', default = "12")
        @Range(min = 1, max = 100) val size: Int,
        @Value(index = 0) val file: String,
        @Option(longName = "format") val format: Format,
        @Option(longName = "tags", separator = ",") val tags: List<String> = emptyList(),
        @Option(longName = "verbose") val verbose: Boolean = false,
        val label: String = "$file-$size"
    )

    @Test
    fun `constructor parameters without defaults drive the same CLI structured help and schema contract`() {
        val spec = Parser.Default.describe<Export>()
        assertEquals(listOf("file", "format"), spec.toJsonSchema()["required"])
        assertContains(Parser.Default.generateHelpText<Export>(), "Usage: app [options] <arg0>")
        val cli = Parser.Default.parseArguments<Export>(arrayOf("in", "--format=JSON", "--tags", "a,b", "--verbose"))
        val fields = mapOf("file" to "in", "format" to "JSON", "tags" to listOf("a", "b"), "verbose" to true)
        val structured = Parser.Default.parseStructured<Export>(fields)
        val expected = Export(12, "in", Format.JSON, listOf("a", "b"), true)
        for (result in listOf(cli, structured)) {
            val parsed = assertIs<ParserResult.Parsed<Export>>(result)
            assertEquals(expected, parsed.value)
            assertEquals(ValueSource.ANNOTATION_DEFAULT, parsed.sources["size"])
            assertFalse("label" in parsed.sources)
        }
        val explicit = Parser.Default.parseArguments<Export>(arrayOf("-b", "9", "doc", "--format=CSV"))
        assertEquals(Export(9, "doc", Format.CSV), explicit.getOrThrow())
        assertEquals("doc-9", explicit.getOrThrow().label)
    }

    @Test
    fun `missing and invalid arguments retain their individual diagnostics`() {
        for (result in listOf(
            Parser.Default.parseArguments<Export>(emptyArray()),
            Parser.Default.parseStructured<Export>(emptyMap())
        )) {
            val errors = assertIs<ParserResult.NotParsed<Export>>(result).errors
            assertEquals(setOf("file", "format"), errors.map { it.field }.toSet())
            assertTrue(errors.all { it is ParseError.MissingRequired })
        }
        val invalid = Parser.Default.parseArguments<Export>(arrayOf("in", "--format=CSV", "--batch-size=0"))
        val error = assertIs<ParserResult.NotParsed<Export>>(invalid).errors.single()
        assertIs<ParseError.ValidationFailed>(error)
        assertEquals(2, error.tokenIndex)
        assertEquals("batch-size", error.field)
    }

    @OptionGroup("input", required = true)
    data class Input(
        @Option(longName = "text", group = "input", default = "hello") val text: String? = null,
        @Value(index = 0, group = "input") val file: String? = null
    )

    @Test
    fun `alternate group member suppresses annotation default and retains Kotlin default`() {
        assertEquals(Input("hello"), Parser.Default.parseArguments<Input>(emptyArray()).getOrThrow())
        assertEquals(Input(file = "data"), Parser.Default.parseArguments<Input>(arrayOf("data")).getOrThrow())
        assertEquals(Input(file = "data"), Parser.Default.parseStructured<Input>(mapOf("file" to "data")).getOrThrow())
        assertTrue(Parser.Default.parseArguments<Input>(arrayOf("data", "--text=a")).isFailure())
    }

    @ConfigFile("build/test-inputs/immutable.properties", strict = true)
    data class Source(
        @Option(longName = "source", default = "local") @EnvVar("COMMANDLINE_KTX_TEST_SOURCE")
        val address: String = "initial"
    )

    @Test
    fun `constructor binding evaluates config and environment on each CLI call only`() {
        val path = Path.of("build/test-inputs/immutable.properties")
        Files.createDirectories(path.parent)
        Files.writeString(path, "source=file", StandardOpenOption.CREATE_NEW)
        try {
            val parsed = assertIs<ParserResult.Parsed<Source>>(Parser.Default.parseArguments<Source>(emptyArray()))
            assertEquals(Source("file"), parsed.value)
            assertEquals(ValueSource.CONFIG, parsed.sources["address"])
            assertEquals(Source("argv"), Parser.Default.parseArguments<Source>(arrayOf("--source=argv")).getOrThrow())
            assertEquals(Source("local"), Parser.Default.parseStructured<Source>(emptyMap()).getOrThrow())
        } finally {
            Files.delete(path)
        }
        assertEquals(Source("from-env"), Parser.Default.parseArguments<Source>(emptyArray()).getOrThrow())
    }

    data class Secret(@Option(longName = "key", sensitive = true) val key: String) {
        init {
            created++
            require(key != "hidden") { key }
        }

        companion object {
            var created = 0
        }
    }

    @Test
    fun `initialization happens once after validation and exceptions never echo constructor inputs`() {
        Secret.created = 0
        Parser.Default.describe<Secret>().toJsonSchema()
        assertTrue(Parser.Default.parseArguments<Secret>(arrayOf("--key=x", "--extra")).isFailure())
        assertEquals(0, Secret.created)
        val failed = Parser.Default.parseStructured<Secret>(mapOf("key" to "hidden"))
        val error = assertIs<ParserResult.NotParsed<Secret>>(failed).errors.single()
        assertIs<ParseError.InitializationFailed>(error)
        assertFalse("hidden" in error.message)
        assertEquals(1, Secret.created)
    }

    @Test
    fun `constructor arguments use registered converters`() {
        data class Code(val text: String)
        data class Task(@Option(longName = "code") val code: Code)
        val parser = Parser(mapOf(Code::class to object : TypeConverter<Code> {
            override fun convert(value: String): Code = Code(value.uppercase())
        }))
        assertEquals(Task(Code("ABC")), parser.parseArguments<Task>(arrayOf("--code=abc")).getOrThrow())
        assertEquals(Task(Code("ABC")), parser.parseStructured<Task>(mapOf("code" to "abc")).getOrThrow())
    }

    @Test
    fun `unbound constructor or read-only body fields fail during description`() {
        data class Unbound(@Value(index = 0) val file: String, val hidden: Int)
        data class Body(val name: String = "") {
            @Option(longName = "file") val field: String = "computed"
        }
        class NonData(@Option(longName = "name") val name: String)
        for (type in listOf(Unbound::class, Body::class, NonData::class)) {
            assertFailsWith<IllegalArgumentException> { Parser.Default.describe(type) }
            val invalid = Parser.Default.parseStructured(type, emptyMap())
            assertEquals("schema", assertIs<ParserResult.NotParsed<*>>(invalid).errors.single().field)
        }
    }
}
