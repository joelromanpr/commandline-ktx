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
import com.joelromanpr.commandline.ktx.converters.TypeConverter
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

class McpInputContractTest {
    data class Identifier(val id: Int)
    data class Named(@Option(longName = "key") var identifier: Identifier? = null)
    data class Positional(@Value(index = 0) var identifier: Identifier? = null)
    data class Count(@Option(longName = "count") var count: Int = 0)

    private val schemas = mapOf<KClass<*>, Map<String, Any?>>(Identifier::class to mapOf("type" to "string"))

    @Test
    fun `standalone schemas can describe custom types but tools require registered converters`() {
        val schema = Parser.Default.describe<Named>().toJsonSchema(schemas)
        assertTrue("key" in assertIs<Map<*, *>>(schema["properties"]))

        val named = assertFailsWith<IllegalArgumentException> {
            Parser.Default.mcpTool<Named>("find", "Find by key", schemas)
        }
        assertTrue(named.message.orEmpty().contains("key"))
        val positional = assertFailsWith<IllegalArgumentException> {
            Parser.Default.mcpTool<Positional>("find", "Find by identifier", schemas)
        }
        assertTrue(positional.message.orEmpty().contains("identifier"))
    }

    @Test
    fun `custom converters survive caller registry changes and reject invalid strings before dispatch`() {
        val registry = mutableMapOf<KClass<*>, TypeConverter<*>>(
            Identifier::class to object : TypeConverter<Identifier> {
                override fun convert(value: String): Identifier = Identifier(value.toInt())
            }
        )
        val parser = Parser(converters = registry)
        val tool = parser.mcpTool<Named>("find", "Find by key", schemas)
        registry.clear()

        val result = tool.invoke(mapOf("key" to "42")) { it.identifier }
        assertEquals(Identifier(42), assertIs<McpInvocationResult.Success<*>>(result).value)
        val invalid = tool.invoke(mapOf("key" to "bad")) { fail("Invalid key reached the handler") }
        assertEquals("key", assertIs<McpInvocationResult.InvalidArguments>(invalid).errors.single().field)
    }

    @Test
    fun `adding a converter cannot change the advertised integer input`() {
        val registry = mutableMapOf<KClass<*>, TypeConverter<*>>()
        val tool = Parser(registry).mcpTool<Count>("count", "Count items")
        registry[Int::class] = object : TypeConverter<Int> {
            override fun convert(value: String): Int = value.length
        }

        val result = tool.invoke(mapOf("count" to 2.0)) { it.count }
        assertEquals(2, assertIs<McpInvocationResult.Success<*>>(result).value)
        for (raw in listOf("2", 2.5)) {
            val invalid = tool.invoke(mapOf("count" to raw)) { fail("Invalid count reached the handler") }
            assertIs<McpInvocationResult.InvalidArguments>(invalid)
        }
    }
}
