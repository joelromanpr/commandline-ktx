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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DemoTest {
    @Test
    fun `one name gets one greeting through either entry point`() {
        val cli = Parser.Default.parseArguments<Greet>(arrayOf("--name", "Ada")).getOrThrow()
        assertEquals(listOf("Hello, Ada!"), cli.messages())
        val reply = callAgent("""{"name":"Ada"}""")
        assertEquals(false, reply["isError"])
        assertEquals(mapOf("messages" to cli.messages()), reply["structuredContent"])
    }

    @Test
    fun `option aliases and canonical JSON fields select the same behavior`() {
        val args = arrayOf("-n", "Ada", "-c", "2", "--case", "UPPER", "--text", "Hi")
        val cli = Parser.Default.parseArguments<Greet>(args).getOrThrow()
        val reply = callAgent("""{"name":"Ada","count":2,"case":"UPPER","text":"Hi"}""")
        assertEquals(listOf("HI, ADA!", "HI, ADA!"), cli.messages())
        assertEquals(mapOf("messages" to cli.messages()), reply["structuredContent"])
    }

    @Test
    fun `the tool advertises the same limits it enforces`() {
        val descriptor = greetTool.descriptor()
        val input = descriptor["inputSchema"] as Map<*, *>
        val properties = input["properties"] as Map<*, *>
        val count = properties["count"] as Map<*, *>
        assertEquals(listOf("name"), input["required"])
        assertEquals(1, count["minimum"])
        assertEquals(5, count["maximum"])
        assertEquals(listOf("messages"), (descriptor["outputSchema"] as Map<*, *>)["required"])

        for (value in listOf("0", "6", "1.000000000000000001", "\"2\"")) {
            assertEquals(true, callAgent("""{"name":"Ada","count":$value}""")["isError"])
        }
    }

    @Test
    fun `the host rejects malformed ambiguous or unknown inputs without reflecting their values`() {
        for (input in listOf(
            "", "null", """{"name":"private",}""", """[["name","private"]]""",
            """{"name":"private","name":"Ada"}""", """{"name":"private"} {}""",
            """{"name":"private","unknown":true}""", """{"count":2}"""
        )) {
            val reply = callAgent(input)
            assertEquals(true, reply["isError"])
            assertFalse("structuredContent" in reply)
            assertFalse("private" in reply.toString())
        }
    }
}
