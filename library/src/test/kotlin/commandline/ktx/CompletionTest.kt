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
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class CompletionTest {
    enum class Format { JSON, CSV, `unsafe choice`, `$(unsafe)` }
    enum class Secret { HIDDEN }

    class Create {
        @Option(shortName = 'f', longName = "format") var format = Format.JSON
        @Option(shortName = 'v', longName = "verbose") var verbose = false
        @Option(longName = "token", sensitive = true) var token: Secret? = null
        @Option(longName = "name", helpText = "unsafe metadata", default = "private-default") var name = ""
    }

    class ListUsers {
        @Option(longName = "limit") var limit = 0
    }

    private val tree = CommandTree("desk", mapOf(
        "users create" to Create::class,
        "users list" to ListUsers::class,
        "status" to ListUsers::class
    ))

    @Test
    fun `static scripts contain safe names without sensitive choices metadata or shell evaluation`() {
        for (shell in Shell.entries) {
            val spec = tree.describe("users create")
            assertFailsWith<IllegalArgumentException> { spec.generateCompletionScript("app; echo bad", shell) }
            val standalone = spec.generateCompletionScript("desk-tool", shell)
            assertFalse("--limit" in standalone)
            for (script in listOf(standalone, tree.generateCompletionScript(shell))) {
                for (expected in listOf("--format", "-f", "JSON", "CSV", "--token")) assertContains(script, expected)
                for (excluded in listOf("unsafe", "private-default", "HIDDEN", "eval")) assertFalse(excluded in script)
            }
        }
    }

    @Test
    fun `installed shells return candidates only for the current command and value context`() {
        val directory = Files.createTempDirectory("commandline-shells").toFile()
        try {
            for (shell in Shell.entries) {
                val executable = System.getenv("PATH").split(File.pathSeparator)
                    .map { File(it, shell.name.lowercase()) }.firstOrNull { it.canExecute() } ?: continue
                println("Checking $shell completion using $executable")
                val script = tree.generateCompletionScript(shell)
                fun check(line: String, vararg expected: String) {
                    val actual = query(shell, executable, directory, script, line)
                    assertEquals(expected.toSet(), actual, "$shell completions for '$line'")
                }
                check("desk ", "users", "status")
                check("desk users ", "create", "list")
                check("desk users create --f", "--format")
                check("desk users create --verbose --n", "--name")
                check("desk users create --name list --f", "--format")
                check("desk users create -f ", "CSV", "JSON")
                check("desk users create --format J", "JSON")
                check("desk users create --format=J", "--format=JSON")
                check("desk users create --verbose=f", "--verbose=false")
                check("desk users create --token ")
                check("desk users create --name Ada -v --f", "--format")
                check("desk users create --format=CSV -v", "-v")
                check("desk users create -f J", "JSON")
                check("desk users create --name ")
                val single = tree.describe("users create").generateCompletionScript("desk", shell)
                assertEquals(setOf("JSON", "CSV"), query(shell, executable, directory, single, "desk -f "))
                check("desk users create -- --f")
                check("desk users list --", "--limit")
                check("desk unknown create --")
                if (shell == Shell.BASH) {
                    val readline = "COMP_WORDBREAKS='='\n$script"
                    val attached = query(shell, executable, directory, readline, "desk users create --format=J")
                    assertEquals(setOf("JSON"), attached)
                    check("desk users create --verbose = t", "true")
                    check("desk users create --format =", "CSV", "JSON")
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    // Bash and Zsh expose the command line to a function. Stub only Zsh's interactive
    // registration and display builtins. Fish provides a noninteractive completion query.
    private fun query(shell: Shell, binary: File, home: File, script: String, line: String): Set<String> {
        val words = line.split(' ')
        val args = when (shell) {
            Shell.BASH -> listOf("--noprofile", "--norc", "-c", """
                COMP_WORDBREAKS=' '
                $script
                COMP_WORDS=("${'$'}@")
                COMP_CWORD=${'$'}((${'$'}#-1))
                __commandline_desk
                printf '%s\n' "${'$'}{COMPREPLY[@]}"
            """.trimIndent(), "test") + words
            Shell.ZSH -> listOf("-f", "-c", """
                compdef() { handler=${'$'}1; }
                compadd() {
                    shift
                    for candidate in "${'$'}@"; do
                        [[ "${'$'}candidate" == "${'$'}{words[CURRENT]}"* ]] && print -r -- "${'$'}candidate"
                    done
                }
                $script
                words=("${'$'}@")
                CURRENT=${'$'}#
                "${'$'}handler"
                exit 0
            """.trimIndent(), "test") + words
            Shell.FISH -> listOf("--no-config", "-c", "$script\ncomplete -C \"\$argv[1]\"", line)
        }
        val process = ProcessBuilder(listOf(binary.absolutePath) + args)
            .directory(home)
            .redirectErrorStream(true)
            .apply {
                environment()["HOME"] = home.absolutePath
                environment().remove("BASH_ENV")
            }.start()
        val output = process.inputStream.bufferedReader().readLines()
        assertEquals(0, process.waitFor(), "$shell failed: $output")
        return output.filter { it.isNotBlank() }.toSet()
    }
}
