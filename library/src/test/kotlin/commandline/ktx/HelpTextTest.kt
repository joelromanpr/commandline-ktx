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

import com.joelromanpr.commandline.ktx.annotations.Application
import com.joelromanpr.commandline.ktx.annotations.ConfigFile
import com.joelromanpr.commandline.ktx.annotations.EnvVar
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.OptionGroup
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.converters.TypeConverter
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HelpTextTest {
    @Application(name = "Data Import", version = "1.5", description = "Read a dataset.")
    @ConfigFile("import.properties")
    @OptionGroup(name = "source", required = true, helpText = "Choose exactly one data source.")
    class ImportOptions {
        @Option(shortName = 'v', longName = "verbose", helpText = "Show progress.")
        var verbose = false

        @Option(shortName = 'b', longName = "batch-size", default = "5", required = true)
        @Range(min = 1, max = 10)
        var size = 1

        @Option(longName = "token", required = true, sensitive = true)
        @EnvVar("IMPORT_TOKEN")
        var token = "private-initial-value"

        @Option(shortName = 'l', separator = ",")
        var labels = emptyList<String>()

        @Option(longName = "text", group = "source")
        var text: String? = null

        @Value(index = 1, group = "source", helpText = "File to import.")
        var file: String? = null

        @Value(index = 0, required = true)
        @Range(min = 1, max = 4)
        var partition = 1
    }

    @Test
    fun `help shows usage and declared constraints in canonical order`() {
        val help = Parser.Default.generateHelpText<ImportOptions>()
        assertContains(help, "Data Import 1.5\nRead a dataset.")
        assertContains(help, "Usage: data-import [options] <arg0> [arg1]")
        assertContains(help, "Configuration file: import.properties")
        val options = help.substringAfter("Options:\n").substringBefore("\nOption Groups:")
        assertTrue(options.indexOf("--batch-size") < options.indexOf("--verbose"))
        assertContains(options, "-v, --verbose[=true|false]")
        assertContains(options, "Show progress.")
        val batch = options.lineSequence().single { "--batch-size" in it }
        assertContains(batch, "-b, --batch-size <Int>")
        assertContains(batch, "(optional) (range: 1..10) (default: 5)")
        val token = options.lineSequence().single { "--token" in it }
        assertContains(token, "(required) (sensitive) (env: IMPORT_TOKEN)")
        assertFalse(help.contains("private-initial-value"))
        assertContains(options, "-l <String[]>")
        assertContains(options, "(separator: \",\")")
        assertContains(help, "source (required): --text, <arg1>\n    Choose exactly one data source.")
        assertContains(help, "<arg0> partition (Int)")
        assertContains(help, "(required) (range: 1..4)")
        assertContains(help, "<arg1> file (String)")
        assertContains(help, "File to import. (optional)")
        assertTrue(help.lines().all { it == it.trimEnd() })
    }

    enum class Format { CSV, JSON }

    class ExportOptions {
        @Option(longName = "format")
        var format = Format.CSV

        @Value(index = 0)
        var fallback = Format.JSON
    }

    @Test
    fun `enum choices reflect built-in conversion only`() {
        val builtIn = Parser.Default.generateHelpText<ExportOptions>()
        assertEquals(2, builtIn.lines().count { "(choices: CSV, JSON)" in it })
        val converter = object : TypeConverter<Format> {
            override fun convert(value: String): Format = error("Help must not invoke converters")
        }
        val custom = Parser(mapOf(Format::class to converter)).generateHelpText<ExportOptions>()
        assertFalse("CSV" in custom || "JSON" in custom)
    }

    @Test
    fun `a group with an annotation fallback can be omitted`() {
        @OptionGroup("source", required = true)
        class Inputs {
            @Option(longName = "text", default = "hello", group = "source") var text: String? = null
            @Option(longName = "file", group = "source") var file: String? = null
        }
        assertEquals("hello", Parser.Default.parseArguments<Inputs>(emptyArray()).getOrThrow().text)
        assertContains(Parser.Default.generateHelpText<Inputs>(), "source (optional, default: --text)")
    }

    @Test
    fun `help for an empty command includes no empty sections`() {
        class Empty
        assertEquals("Usage: app\n", Parser.Default.generateHelpText<Empty>())
    }
}
