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
import com.joelromanpr.commandline.ktx.converters.TypeConverter
import com.joelromanpr.commandline.ktx.core.ParserResult
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CommandReuseTest {
    class Input {
        @Option(longName = "count", shortName = 'c') var count: Int = 1
    }

    @Test
    fun `cached command does not share values sources or converter bindings`() {
        val parser = Parser.Default
        val spec = parser.describe<Input>()
        val first = assertIs<ParserResult.Parsed<Input>>(parser.parseArguments<Input>(arrayOf("-c", "3")))
        val next = assertIs<ParserResult.Parsed<Input>>(parser.parseStructured<Input>(emptyMap()))
        assertSame(spec, parser.describe(Input::class))
        assertNotSame(first.value, next.value)
        assertEquals(1, next.value.count)
        assertTrue(next.sources.isEmpty())
        val custom = Parser(mapOf(Int::class to object : TypeConverter<Int> {
            override fun convert(value: String): Int = value.length
        }))
        assertEquals(InputKind.CUSTOM, custom.describe<Input>().options.single().kind)
        assertEquals(3, custom.parseStructured<Input>(mapOf("count" to "abc")).getOrThrow().count)
        assertEquals(InputKind.INTEGER, spec.options.single().kind)
        assertTrue(parser.parseStructured<Input>(mapOf("count" to "abc")).isFailure())
    }

    @Test
    fun `parallel calls share only metadata`() {
        val parser = Parser()
        val pool = Executors.newFixedThreadPool(4)
        try {
            val calls = (1..32).map { count ->
                Callable {
                    val result = if (count % 2 == 0) {
                        parser.parseArguments<Input>(arrayOf("--count=$count"))
                    } else {
                        parser.parseStructured<Input>(mapOf("count" to count))
                    }
                    result.getOrThrow().count
                }
            }
            assertEquals((1..32).toList(), pool.invokeAll(calls).map { it.get() })
        } finally {
            pool.shutdownNow()
        }
    }
}
