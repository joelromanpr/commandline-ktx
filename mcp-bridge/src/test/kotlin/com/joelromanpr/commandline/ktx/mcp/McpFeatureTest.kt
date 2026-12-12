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
import com.joelromanpr.commandline.ktx.annotations.Value
import com.joelromanpr.commandline.ktx.converters.SchemaAwareTypeConverter
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.fail

class McpFeatureTest {
    enum class Pricing { RETAIL, WHOLESALE }
    data class Sku(val code: String)

    private object SkuConverter : SchemaAwareTypeConverter<Sku> {
        private val pattern = Regex("^SKU-[0-9]{4}$")
        override val schema: Map<String, Any?> = mapOf("type" to "string", "pattern" to pattern.pattern)

        override fun convert(value: String): Sku {
            require(pattern.matches(value))
            return Sku(value)
        }
    }

    data class Quote(
        @Value(index = 0, required = true) var sku: Sku? = null,
        @Option(longName = "pricing", required = true) var pricing: Pricing = Pricing.RETAIL,
        @Option(longName = "quantity", required = true) var quantity: Long = 0,
        @Option(longName = "discount", required = true) var discount: Float = 0f,
        @Option(longName = "unit-price", required = true) var unitPrice: BigDecimal = BigDecimal.ZERO
    )

    private val tool = Parser(mapOf(Sku::class to SkuConverter)).mcpTool<Quote>("quote", "Estimate a price")
    private val arguments = mapOf(
        "sku" to "SKU-0042",
        "pricing" to "WHOLESALE",
        "quantity" to 4294967296L,
        "discount" to 0.125,
        "unit-price" to BigDecimal("0.12345678901234567890")
    )

    @Test
    fun `host can discover and invoke a typed quote without supplying a separate schema`() {
        val schema = assertIs<Map<*, *>>(tool.descriptor()["inputSchema"])
        val properties = assertIs<Map<*, *>>(schema["properties"])
        fun field(name: String) = assertIs<Map<*, *>>(properties[name])

        assertEquals(arguments.keys, assertIs<List<*>>(schema["required"]).toSet())
        assertEquals("string", field("sku")["type"])
        assertEquals("^SKU-[0-9]{4}$", field("sku")["pattern"])
        assertEquals("string", field("pricing")["type"])
        assertEquals(listOf("RETAIL", "WHOLESALE"), field("pricing")["enum"])
        assertEquals("integer", field("quantity")["type"])
        assertEquals(Long.MAX_VALUE, field("quantity")["maximum"])
        assertEquals("number", field("discount")["type"])
        assertEquals(Float.MAX_VALUE.toString().toDouble(), field("discount")["maximum"])
        assertEquals("number", field("unit-price")["type"])

        val result = tool.invoke(arguments) { it }
        val expected = Quote(
            Sku("SKU-0042"), Pricing.WHOLESALE, 4294967296L, 0.125f, BigDecimal("0.12345678901234567890")
        )
        assertEquals(expected, assertIs<McpInvocationResult.Success<*>>(result).value)
    }

    @Test
    fun `invalid quote fields never reach the handler`() {
        for ((field, value) in listOf(
            "pricing" to "wholesale",
            "pricing" to "UNKNOWN",
            "quantity" to 2.5,
            "quantity" to BigDecimal("9223372036854775808"),
            "discount" to 1e100,
            "unit-price" to "1.00",
            "sku" to "SKU-42"
        )) {
            val result = tool.invoke(arguments + (field to value)) { fail("Invalid $field reached the handler") }
            val invalid = assertIs<McpInvocationResult.InvalidArguments>(result)
            assertEquals(field, invalid.errors.single().field)
        }
    }
}
