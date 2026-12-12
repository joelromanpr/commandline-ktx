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
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.fail

class McpStructuredToolTest {
    class Batch {
        @Option(longName = "count", required = true)
        @Range(min = 1, max = 100)
        var count = 0
    }

    enum class Status { COMPLETE, PARTIAL }

    class Summary {
        @Option(longName = "rows", required = true)
        @Range(min = 1, max = 100)
        var rows = 0

        @Option(longName = "status", required = true) var status = Status.COMPLETE
        @Option(longName = "id") var id = 0L
        @Option(longName = "cost") var cost = BigDecimal.ZERO
        @Option(longName = "ratio") var ratio = 0.0
        @Option(longName = "notes") var notes = emptyList<String>()
        @Option(longName = "cached", default = "false") var cached = false
    }

    private val plain = Parser.Default.mcpTool<Batch>("process", "Process a batch")
    private val tool = plain.withOutputSchema(Summary::class)
    private val arguments = mapOf("count" to 3)
    private val output = mapOf("rows" to 3, "status" to "COMPLETE")

    private fun text(result: Map<String, Any?>): String {
        val block = assertIs<List<*>>(result["content"]).single()
        val content = assertIs<Map<*, *>>(block)
        assertEquals("text", content["type"])
        return assertIs<String>(content["text"])
    }

    @Test
    fun `immutable inputs and outputs share required fields and reject invalid handler results`() {
        data class Request(@Option(longName = "names") val names: List<String>)
        data class Totals(@Option(longName = "total") @Range(min = 0) val count: Int)
        val summary = Parser.Default.mcpTool<Request>("count", "Count names").withOutputSchema(Totals::class)
        val input = mapOf("names" to listOf("Ada", "Lin"))
        val schema = assertIs<Map<*, *>>(summary.descriptor()["outputSchema"])
        assertEquals(listOf("total"), schema["required"])
        assertEquals(mapOf("total" to 2), summary.invoke(input) { mapOf("total" to it.names.size) }["structuredContent"])
        assertEquals(true, summary.invoke(input) { emptyMap() }["isError"])
        assertEquals(true, summary.invoke(input) { mapOf("total" to -1) }["isError"])
        assertEquals(true, summary.invoke(emptyMap()) { fail("Missing names reached handler") }["isError"])
    }

    @Test
    fun `the wrapper advertises the model schema without changing the original bridge`() {
        val descriptor = tool.descriptor()
        assertEquals(plain.descriptor(), descriptor - "outputSchema")
        assertFalse("outputSchema" in plain.descriptor())
        val schema = assertIs<Map<*, *>>(descriptor["outputSchema"])
        assertEquals(Parser.Default.describe<Summary>().toJsonSchema(), schema)
        assertEquals(listOf("rows", "status"), schema["required"])
        assertEquals(false, schema["additionalProperties"])
        assertEquals(McpInvocationResult.Success(3), plain.invoke(arguments) { it.count })
    }

    @Test
    fun `structured content is copied before publication and mirrored as escaped JSON`() {
        val notes = mutableListOf("a\tb", "quote\"\n", "slash\\\u0001")
        val values = linkedMapOf<String, Any?>(
            "rows" to 3, "status" to "PARTIAL", "cost" to BigDecimal("3.00"),
            "ratio" to 0.5, "cached" to false, "notes" to notes
        )
        var calls = 0
        val result = tool.invoke(arguments) {
            calls++
            assertEquals(3, it.count)
            values
        }
        assertEquals(1, calls)
        assertEquals("complete", result["resultType"])
        assertEquals(false, result["isError"])
        val emitted = assertIs<Map<*, *>>(result["structuredContent"])
        assertEquals(values, emitted)
        notes.clear()
        values.clear()
        assertEquals(listOf("a\tb", "quote\"\n", "slash\\\u0001"), emitted["notes"])
        assertEquals(
            """{"rows":3,"status":"PARTIAL","cost":3.00,"ratio":0.5,"cached":false,"notes":["a\tb","quote\"\n","slash\\\u0001"]}""",
            text(result)
        )
    }

    @Test
    fun `only fields supplied by the handler are published`() {
        val result = tool.invoke(arguments) { output }
        assertEquals(output, result["structuredContent"])
        assertEquals("""{"rows":3,"status":"COMPLETE"}""", text(result))
    }

    @Test
    fun `invalid input suppresses the handler and never emits off-schema structured content`() {
        val result = tool.invoke(mapOf("count" to "private-input")) { fail("Handler ran") }
        assertEquals(true, result["isError"])
        assertFalse("structuredContent" in result)
        assertContains(text(result), "INVALID_TYPE")
        assertFalse("private-input" in result.toString())
    }

    @Test
    fun `invalid output returns one safe error without any handler values`() {
        val invalid = listOf(
            output - "rows",
            output + ("rows" to 101),
            output + ("rows" to "3"),
            output + ("status" to "PRIVATE"),
            output + ("status" to null),
            output + ("unknown" to "PRIVATE"),
            output + ("notes" to listOf("PRIVATE", 5)),
            output + ("ratio" to Double.NaN),
            output + ("ratio" to Float.POSITIVE_INFINITY),
            output + ("ratio" to java.util.concurrent.atomic.AtomicInteger(1)),
            output + ("id" to Long.MIN_VALUE.toDouble())
        )
        for (fields in invalid) {
            val result = tool.invoke(arguments) { fields }
            assertEquals(true, result["isError"])
            assertFalse("structuredContent" in result)
            assertContains(text(result), "INVALID_OUTPUT")
            assertFalse("PRIVATE" in result.toString())
        }
        val exact = tool.invoke(arguments) { output + ("id" to Long.MIN_VALUE) }
        assertContains(text(exact), "-9223372036854775808")
    }

    @Test
    fun `unsupported output metadata fails at registration and handler exceptions remain with the host`() {
        class Custom {
            @Option(longName = "id") var id: java.util.UUID? = null
        }
        assertFailsWith<IllegalArgumentException> { plain.withOutputSchema(Custom::class) }
        assertFailsWith<IllegalStateException> { tool.invoke(arguments) { error("Host exception") } }
    }
}
