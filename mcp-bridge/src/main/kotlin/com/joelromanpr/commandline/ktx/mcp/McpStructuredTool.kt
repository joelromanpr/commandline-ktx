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
package com.joelromanpr.commandline.ktx.mcp

import com.joelromanpr.commandline.ktx.Parser
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.reflect.KClass

/**
 * Add a validated object output to this tool. The output model uses the parser's built-in
 * field types. Unsupported declarations fail here, before the host advertises the tool.
 */
public fun <T : Any> McpToolBridge<T>.withOutputSchema(outputClass: KClass<*>): McpStructuredTool<T> =
    McpStructuredTool(this, outputClass)

/** An MCP tool that checks an explicit handler result against its advertised output schema. */
public class McpStructuredTool<T : Any> internal constructor(
    private val bridge: McpToolBridge<T>,
    private val outputClass: KClass<*>
) {
    private val outputSchema = Parser.Default.describe(outputClass).toJsonSchema()

    /** The original tool descriptor with an additional object-root `outputSchema`. */
    public fun descriptor(): Map<String, Any?> = bridge.descriptor() + ("outputSchema" to outputSchema)

    /**
     * Return the fields of an MCP `tools/call` result. Only the supplied fields are sent.
     * The handler runs once on valid input and its exceptions propagate to the host.
     * Invalid arguments or output produce a text-only tool error.
     */
    public fun invoke(
        arguments: Map<String, Any?>,
        handler: (T) -> Map<String, Any?>
    ): Map<String, Any?> {
        val output = when (val result = bridge.invoke(arguments, handler)) {
            is McpInvocationResult.InvalidArguments -> return result.asMcpToolResult() - "structuredContent"
            is McpInvocationResult.Success -> snapshot(result.value) ?: return invalidOutput()
        }
        // Check the decimal tokens clients will receive. For example, the shortest decimal
        // spelling of Long.MIN_VALUE.toDouble() lies outside the signed 64-bit range.
        val wireValues = output.mapValues { (_, value) ->
            if (value is Float || value is Double) value.toString().toBigDecimal() else value
        }
        if (Parser.Default.parseStructured(outputClass, wireValues).isFailure()) return invalidOutput()

        val json = output.entries.joinToString(",", "{", "}") { (key, value) ->
            val encoded = when (value) {
                is String -> value.jsonQuoted()
                is List<*> -> value.joinToString(",", "[", "]") { (it as String).jsonQuoted() }
                else -> value.toString() // Only booleans and finite JSON numbers remain.
            }
            key.jsonQuoted() + ":" + encoded
        }
        return buildMap {
            put("resultType", "complete")
            put("content", listOf(mapOf("type" to "text", "text" to json)))
            put("structuredContent", output)
            put("isError", false)
        }
    }

    // Copy before validation so the host cannot subsequently change the checked values.
    private fun snapshot(values: Map<*, *>): Map<String, Any>? = buildMap {
        for ((name, value) in values) {
            if (name !is String) return null
            val copy = when (value) {
                is String, is Boolean, is Byte, is Short, is Int, is Long -> value
                is Float -> value.takeIf { it.isFinite() } ?: return null
                is Double -> value.takeIf { it.isFinite() } ?: return null
                is BigInteger -> value.takeIf { it.javaClass == BigInteger::class.java } ?: return null
                is BigDecimal -> value.takeIf { it.javaClass == BigDecimal::class.java } ?: return null
                is List<*> -> buildList { value.forEach { add(it as? String ?: return null) } }
                else -> return null
            }
            put(name, copy)
        }
    }

    private fun invalidOutput(): Map<String, Any?> = mapOf(
        "resultType" to "complete",
        "content" to listOf(mapOf("type" to "text", "text" to "INVALID_OUTPUT: Tool output failed validation.")),
        "isError" to true
    )
}
