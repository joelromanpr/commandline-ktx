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
package com.joelromanpr.commandline.ktx.demo

import com.joelromanpr.commandline.ktx.CommandTree
import com.joelromanpr.commandline.ktx.Shell
import com.joelromanpr.commandline.ktx.annotations.Application
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.core.ParserResult
import kotlin.system.exitProcess

sealed interface TextCommand {
    @Application("Count", version = DEMO_VERSION, description = "Count words or lines in a string.")
    data class Count(
        @Value(index = 0, helpText = "Text to measure.") val text: String,
        @Option(longName = "unit", shortName = 'u', default = "WORDS") val unit: UnitOfText
    ) : TextCommand

    @Application("Repeat", version = DEMO_VERSION, description = "Print a string several times.")
    data class Repeat(
        @Value(index = 0) val text: String,
        @Option(longName = "times", shortName = 'n', default = "2")
        @Range(min = 1, max = 10) val times: Int
    ) : TextCommand

    @Application("Completion", version = DEMO_VERSION, description = "Print the completion script for a shell.")
    data class Completion(@Value(index = 0) val shell: Shell) : TextCommand
}

enum class UnitOfText { WORDS, LINES }

private val commands = CommandTree<TextCommand>(
    "text-tools",
    mapOf(
        "text count" to TextCommand.Count::class,
        "text repeat" to TextCommand.Repeat::class,
        "completion" to TextCommand.Completion::class
    )
)

fun main(args: Array<String>) {
    if (args.isEmpty() || args.last() in listOf("-h", "--help") && "--" !in args) {
        val path = args.dropLast(1).joinToString(" ")
        try {
            print(commands.generateHelpText(path))
        } catch (_: IllegalArgumentException) {
            System.err.println("Unknown command. Try text-tools --help")
            exitProcess(2)
        }
        return
    }
    when (val result = commands.parseArguments(args)) {
        is ParserResult.NotParsed -> {
            result.errors.forEach { System.err.println(it.message) }
            System.err.println("Try text-tools --help")
            exitProcess(2)
        }
        is ParserResult.Parsed -> when (val request = result.value.value) {
            is TextCommand.Count -> println(when (request.unit) {
                UnitOfText.WORDS -> Regex("\\S+").findAll(request.text).count()
                UnitOfText.LINES -> request.text.lineSequence().count()
            })
            is TextCommand.Repeat -> repeat(request.times) { println(request.text) }
            is TextCommand.Completion -> print(commands.generateCompletionScript(request.shell))
        }
    }
}
