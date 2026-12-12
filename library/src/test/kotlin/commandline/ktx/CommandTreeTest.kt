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
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CommandTreeTest {
    sealed interface Request

    @Application("Create User", description = "Register a user")
    data class Create(
        @Option(shortName = 'n', longName = "name", required = true) var name: String = "",
        @Option(longName = "count", default = "1") var count: Int = 0,
        @Value(index = 0) var tag: String? = null
    ) : Request

    class ListUsers : Request

    private val tree = CommandTree<Request>("desk", mapOf(
        "users list" to ListUsers::class,
        "users create" to Create::class,
        "admin users create" to Create::class,
        "status" to ListUsers::class
    ))

    @Test
    fun `immutable leaf uses its constructor and keeps original argument offsets`() {
        data class Delete(@Value(index = 0) val user: String, @Option(longName = "id") val id: Long)
        val commands = CommandTree("desk", mapOf("users remove" to Delete::class))
        val args = arrayOf("users", "remove", "Ada", "--id=42")
        val match = commands.parseArguments(args).getOrThrow()
        assertEquals(Delete("Ada", 42L), match.value)
        assertEquals(match, commands.parseStructured("users remove", mapOf("id" to 42, "user" to "Ada")).getOrThrow())
        val invalid = commands.parseArguments(arrayOf("users", "remove", "Ada", "--id=wrong"))
        assertEquals(3, assertIs<ParserResult.NotParsed<*>>(invalid).errors.single().tokenIndex)
    }

    @Test
    fun `nested CLI commands delegate flags defaults and positionals to the selected leaf`() {
        val argv = arrayOf("admin", "users", "create", "-n", "Ada", "--", "--literal")
        val parsed = assertIs<ParserResult.Parsed<*>>(tree.parseArguments(argv))
        assertEquals(CommandMatch("admin users create", Create("Ada", 1, "--literal")), parsed.value)
        assertEquals(ValueSource.CLI, parsed.sources["name"])
        assertEquals(ValueSource.ANNOTATION_DEFAULT, parsed.sources["count"])
        assertIs<ListUsers>(tree.parseArguments(arrayOf("status")).getOrThrow().value)
    }

    @Test
    fun `leaf diagnostics refer to original token positions`() {
        val argv = arrayOf("users", "create", "-n", "Ada", "--count", "oops", "--unknown")
        val errors = assertIs<ParserResult.NotParsed<*>>(tree.parseArguments(argv)).errors
        assertEquals(listOf(4, 6), errors.map { it.tokenIndex })
        assertEquals(listOf("INVALID_TYPE", "UNKNOWN_OPTION"), errors.map { it.code })
    }

    @Test
    fun `namespace and path errors are recoverable and do not echo arbitrary tokens`() {
        for (args in listOf(emptyArray(), arrayOf("users"))) {
            val error = assertIs<ParserResult.NotParsed<*>>(tree.parseArguments(args)).errors.single()
            assertIs<ParseError.MissingRequired>(error)
            assertEquals("command", error.field)
        }
        val args = arrayOf("users", "private-token", "create")
        val error = assertIs<ParserResult.NotParsed<*>>(tree.parseArguments(args)).errors.single()
        assertIs<ParseError.ValidationFailed>(error)
        assertEquals(1, error.tokenIndex)
        assertFalse("private-token" in error.message)
        assertContains(error.message, "create, list")
        assertTrue(tree.parseArguments(arrayOf("users create", "-n", "Ada")).isFailure())
    }

    @Test
    fun `structured calls and schema export use exact paths and canonical names`() {
        val fields = mapOf("name" to "Ada", "count" to 2)
        val result = assertIs<ParserResult.Parsed<*>>(tree.parseStructured("users create", fields))
        assertEquals(CommandMatch("users create", Create("Ada", 2)), result.value)
        assertEquals(ValueSource.STRUCTURED, result.sources["count"])
        assertEquals(listOf("name"), tree.describe("users create").toJsonSchema()["required"])
        assertTrue(tree.parseStructured("users create", mapOf("n" to "Ada")).isFailure())
        for (path in listOf("users", "users  create", "Users create", "users create more")) {
            assertTrue(tree.parseStructured(path, fields).isFailure())
            assertFailsWith<IllegalArgumentException> { tree.describe(path) }
        }
    }

    @Test
    fun `help shows branches and the executable with the complete selected path`() {
        val root = tree.generateHelpText()
        assertContains(root, "Usage: desk <command>")
        assertContains(root, "  admin <command>\n  status\n  users <command>")
        assertContains(tree.generateHelpText("users"), "  create  Register a user")
        val help = tree.generateHelpText("admin users create")
        assertContains(help, "Usage: desk admin users create [options] [arg0]")
        assertContains(help, "-n, --name")
        assertFalse("--name" in tree.generateHelpText("users list"))
        assertFailsWith<IllegalArgumentException> { tree.generateHelpText("unknown") }
    }

    @Test
    fun `registration rejects ambiguous and unsafe names`() {
        assertFailsWith<IllegalArgumentException> { CommandTree<Request>("desk", emptyMap()) }
        assertFailsWith<IllegalArgumentException> {
            CommandTree("desk", mapOf("users list" to ListUsers::class, "users" to Create::class))
        }
        for (path in listOf("", "a ", "a  b", "a;echo", "-h", "a\nb", "a*")) {
            assertFailsWith<IllegalArgumentException> { CommandTree("desk", mapOf(path to Create::class)) }
        }
    }
}
