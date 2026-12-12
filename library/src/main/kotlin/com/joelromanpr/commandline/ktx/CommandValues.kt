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

import com.joelromanpr.commandline.ktx.core.ParseError
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.core.ValueSource
import kotlin.reflect.KFunction
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KParameter
import kotlin.reflect.KProperty1
import kotlin.reflect.full.createInstance

/** Bindings are shared, but argument values and constructed instances belong to one parse. */
internal class ConstructorBinding<T : Any>(val constructor: KFunction<T>) {
    val parameters = constructor.parameters.associateBy { requireNotNull(it.name) }
}

internal sealed class CommandValues<T : Any> {
    abstract fun set(property: KProperty1<T, *>, value: Any)
    protected abstract fun construct(): T

    private class Mutable<T : Any>(private val instance: T) : CommandValues<T>() {
        override fun set(property: KProperty1<T, *>, value: Any) {
            @Suppress("UNCHECKED_CAST")
            (property as KMutableProperty1<T, Any>).set(instance, value)
        }

        override fun construct(): T = instance
    }

    private class Primary<T : Any>(private val binding: ConstructorBinding<T>) : CommandValues<T>() {
        private val arguments = mutableMapOf<KParameter, Any>()

        override fun set(property: KProperty1<T, *>, value: Any) {
            arguments[binding.parameters.getValue(property.name)] = value
        }

        // Omitted parameters stay absent so Kotlin evaluates their defaults exactly once.
        override fun construct(): T = binding.constructor.callBy(arguments)
    }

    fun finish(errors: List<ParseError>, sources: Map<String, ValueSource>): ParserResult<T> {
        if (errors.isNotEmpty()) return ParserResult.NotParsed(errors)
        val result = try {
            construct()
        } catch (_: Exception) {
            // Constructor exceptions can include sensitive arguments.
            return ParserResult.NotParsed(listOf(ParseError.InitializationFailed("Command construction failed.")))
        }
        return ParserResult.Parsed(result).withSources(sources)
    }

    companion object {
        fun <T : Any> create(spec: CommandSpec<T>): CommandValues<T> =
            spec.binding?.let { Primary(it) } ?: Mutable(spec.commandClass.createInstance())
    }
}
