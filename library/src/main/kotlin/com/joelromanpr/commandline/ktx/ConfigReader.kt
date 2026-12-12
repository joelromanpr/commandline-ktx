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
import java.io.File

internal fun readConfig(
    path: String,
    knownNames: Set<String>,
    strict: Boolean,
    errors: MutableList<ParseError>
): Map<String, String> {
    val file = File(path)
    if (!file.exists()) return emptyMap()

    val values = mutableMapOf<String, String>()
    file.useLines { lines ->
        lines.forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith('#')) return@forEachIndexed
            val delimiter = line.indexOf('=')
            val key = line.substringBefore('=').trim()
            val problem = when {
                !strict -> null
                delimiter < 0 -> "Expected key=value"
                key.isEmpty() -> "Empty configuration key"
                key !in knownNames -> "Unknown configuration key"
                key in values -> "Duplicate configuration key"
                else -> null
            }
            if (problem != null) {
                // Even the apparent key can contain a secret on a malformed line.
                errors.add(ParseError.ValidationFailed("config", "$problem on line ${index + 1}."))
            } else if (delimiter >= 0) {
                values[key] = line.substring(delimiter + 1).trim()
            }
        }
    }
    return values
}
