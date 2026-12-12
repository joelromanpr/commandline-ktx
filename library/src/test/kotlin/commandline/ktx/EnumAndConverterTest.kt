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
import com.joelromanpr.commandline.ktx.converters.SchemaAwareTypeConverter
import com.joelromanpr.commandline.ktx.core.ParserResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnumAndConverterTest {
    enum class Kind {
        CSV, JSON;

        override fun toString(): String = name.lowercase()
    }

    data class Input(
        @Option(longName = "format", default = "CSV") var format: Kind = Kind.JSON,
        @Value(index = 0) var fallback: Kind? = null
    )

    @Test
    fun `only exact native names are accepted for options and positional values`() {
        val parser = Parser.Default
        val fields = assertIs<Map<*, *>>(parser.describe<Input>().toJsonSchema()["properties"])
        for (name in listOf("format", "fallback")) {
            assertEquals(mapOf("type" to "string", "enum" to listOf("CSV", "JSON")), fields[name])
        }
        val cli = parser.parseArguments<Input>(arrayOf("--format", "JSON", "CSV"))
        assertEquals(Input(Kind.JSON, Kind.CSV), cli.getOrThrow())
        assertEquals(Input(Kind.CSV, Kind.JSON), parser.parseStructured<Input>(mapOf("fallback" to "JSON")).getOrThrow())
        for (result in listOf(
            parser.parseArguments<Input>(arrayOf("--format=csv")),
            parser.parseArguments<Input>(arrayOf("OTHER")),
            parser.parseStructured<Input>(mapOf("format" to 1)),
            parser.parseStructured<Input>(mapOf("fallback" to "json"))
        )) {
            assertEquals("INVALID_TYPE", assertIs<ParserResult.NotParsed<Input>>(result).errors.single().code)
        }
    }

    @Test
    fun `an invalid enum default fails before parsing even with an override`() {
        data class Bad(@Option(longName = "format", default = "missing") var format: Kind = Kind.CSV)
        assertFailsWith<IllegalArgumentException> { Parser.Default.describe<Bad>() }
        val result = Parser.Default.parseArguments<Bad>(arrayOf("--format=JSON"))
        assertEquals("schema", assertIs<ParserResult.NotParsed<Bad>>(result).errors.single().field)
    }

    class CustomInput {
        @Option(longName = "format") var format: Kind? = null
    }

    private class FormatConverter(override val schema: Map<String, Any?>) : SchemaAwareTypeConverter<Kind> {
        override fun convert(value: String): Kind {
            require(value == "table")
            return Kind.CSV
        }
    }

    @Test
    fun `custom conversion replaces built-in choices and snapshots the nested schema`() {
        val choices = mutableListOf("table")
        val examples = arrayOf("table")
        val schema = mutableMapOf<String, Any?>("type" to "string", "enum" to choices, "examples" to examples)
        val parser = Parser(mapOf(Kind::class to FormatConverter(schema)))
        schema.clear()
        choices.clear()
        examples[0] = "changed"
        val spec = parser.describe<CustomInput>()
        assertNull(spec.options.single().enumNames)
        val fields = assertIs<Map<*, *>>(spec.toJsonSchema()["properties"])
        assertEquals(listOf("table"), assertIs<Map<*, *>>(fields["format"])["enum"])
        assertEquals(listOf("table"), assertIs<Map<*, *>>(fields["format"])["examples"])
        assertEquals(Kind.CSV, parser.parseArguments<CustomInput>(arrayOf("--format=table")).getOrThrow().format)
        assertEquals(Kind.CSV, parser.parseStructured<CustomInput>(mapOf("format" to "table")).getOrThrow().format)
        assertTrue(parser.parseStructured<CustomInput>(mapOf("format" to "CSV")).isFailure())
        val override = mapOf("type" to "string", "const" to "table")
        val exported = spec.toJsonSchema(mapOf(Kind::class to override))
        assertEquals(override, assertIs<Map<*, *>>(exported["properties"])["format"])
        assertFailsWith<IllegalArgumentException> {
            spec.toJsonSchema(mapOf(Kind::class to mapOf("type" to "integer")))
        }
    }

    @Test
    fun `schema providers must declare string input`() {
        for (schema in listOf(emptyMap(), mapOf("type" to "object"))) {
            assertFailsWith<IllegalArgumentException> { Parser(mapOf(Kind::class to FormatConverter(schema))) }
        }
    }
}
