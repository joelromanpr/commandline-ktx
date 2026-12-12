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

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.ToNumberPolicy
import com.google.gson.reflect.TypeToken
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.mcp.mcpTool
import com.joelromanpr.commandline.ktx.mcp.withOutputSchema
import kotlin.system.exitProcess

data class Greetings(@Option(longName = "messages") val messages: List<String>)

internal val greetTool = Parser.Default
    .mcpTool<Greet>("greet", "Return one or more greetings for a name.")
    .withOutputSchema(Greetings::class)

// JSON belongs to the demo host. The bridge works with typed maps.
private val json = GsonBuilder()
    .setStrictness(Strictness.STRICT)
    .setObjectToNumberStrategy(ToNumberPolicy.BIG_DECIMAL)
    .create()

private val argumentsType = object : TypeToken<Map<String, Any?>>() {}

internal fun callAgent(input: String): Map<String, Any?> {
    // Gson also accepts arrays of pairs for a Map. The tool requires an object.
    val fields = try {
        if (input.trimStart().startsWith('{')) json.fromJson(input, argumentsType) else null
    } catch (_: JsonParseException) {
        null
    } ?: return mapOf(
        "isError" to true,
        "content" to listOf(mapOf("type" to "text", "text" to "Expected one JSON object on stdin."))
    )

    return greetTool.invoke(fields) { request ->
        mapOf("messages" to request.messages())
    }
}

internal fun runAgent(args: List<String>) {
    val result = when (args.singleOrNull()) {
        "describe" -> greetTool.descriptor()
        "call" -> callAgent(System.`in`.reader(Charsets.UTF_8).readText())
        else -> {
            System.err.println("Use demo agent describe or pipe one JSON object to demo agent call.")
            exitProcess(2)
        }
    }
    println(json.toJson(result))
}
