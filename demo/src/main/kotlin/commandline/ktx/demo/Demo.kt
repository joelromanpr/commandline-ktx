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

import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Application
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.core.ParserResult
import kotlin.system.exitProcess

internal const val DEMO_VERSION = "2.2.0"

enum class GreetingCase { ORIGINAL, UPPER, LOWER }

@Application("demo", version = DEMO_VERSION, description = "Make a greeting for the terminal or an agent.")
data class Greet(
    @Option(shortName = 'n', longName = "name", helpText = "Who to greet.") val name: String,
    @Option(longName = "text", default = "Hello", helpText = "Opening word.") val text: String,
    @Option(longName = "case", default = "ORIGINAL", helpText = "Letter case.") val letterCase: GreetingCase,
    @Option(shortName = 'c', longName = "count", default = "1", helpText = "Number of greetings.")
    @Range(min = 1, max = 5) val count: Int
) {
    fun messages(): List<String> {
        val greeting = "$text, $name!"
        val message = when (letterCase) {
            GreetingCase.ORIGINAL -> greeting
            GreetingCase.UPPER -> greeting.uppercase()
            GreetingCase.LOWER -> greeting.lowercase()
        }
        return List(count) { message }
    }
}

fun main(args: Array<String>) {
    when {
        args.isEmpty() || args.takeWhile { it != "--" }.any { it == "--help" || it == "-h" } -> {
            println(Parser.Default.generateHelpText<Greet>())
            println("Try it")
            println("  demo --name Ada --count 2")
            println("  demo agent describe")
            println("""  echo '{"name":"Ada"}' | demo agent call""")
        }
        args.first() == "agent" -> runAgent(args.drop(1))
        else -> when (val result = Parser.Default.parseArguments<Greet>(args)) {
            is ParserResult.Parsed -> result.value.messages().forEach(::println)
            is ParserResult.NotParsed -> {
                result.errors.forEach { System.err.println(it.message) }
                System.err.println("Try demo --help")
                exitProcess(2)
            }
        }
    }
}
