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
package com.joelromanpr.commandline.ktx.converters

public interface TypeConverter<T : Any> {
    public fun convert(value: String): T
}

/**
 * Supplies a JSON Schema for the strings accepted by [convert].
 * The parser snapshots [schema] at construction. A schema passed explicitly at export
 * takes precedence. The converter is responsible for enforcing any advertised constraints.
 */
public interface SchemaAwareTypeConverter<T : Any> : TypeConverter<T> {
    /** A JSON-compatible schema with a root type of string. */
    public val schema: Map<String, Any?>
}
