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

import kotlin.reflect.KClass

/** Render only declared metadata, without constructing a command or reading fallback values. */
internal fun formatHelp(spec: CommandSpec<*>, invocation: String? = null): String = buildString {
    val name = spec.applicationName?.takeIf { it.isNotBlank() }
    if (name != null) {
        appendLine(listOfNotNull(name, spec.applicationVersion?.takeIf { it.isNotBlank() }).joinToString(" "))
        spec.applicationDescription?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
        appendLine()
    }

    append("Usage: ")
    append(invocation ?: name?.lowercase()?.replace(" ", "-") ?: "app")
    if (spec.options.isNotEmpty()) append(" [options]")
    for (value in spec.positionals) {
        append(if (value.required) " <arg${value.index}>" else " [arg${value.index}]")
    }
    appendLine()
    spec.configFile?.let { appendLine("\nConfiguration file: $it") }

    if (spec.options.isNotEmpty()) {
        appendLine("\nOptions:")
        appendRows(spec.options.map { option ->
            val aliases = listOfNotNull(
                option.shortName?.let { "-$it" },
                option.longName?.let { "--$it" }
            ).joinToString(", ")
            val syntax = if (option.kind == InputKind.BOOLEAN) {
                "[=true|false]"
            } else {
                " <${typeLabel(option.kind, option.kotlinType)}>"
            }
            val details = inputDetails(
                option.description, option.required && option.defaultValue == null,
                option.minimum, option.maximum, if (option.sensitive) null else option.enumNames
            ) + listOfNotNull(
                if (option.sensitive) "(sensitive)" else option.defaultValue?.let { "(default: $it)" },
                option.environmentVariable?.let { "(env: $it)" },
                option.separator?.takeIf { option.kind == InputKind.STRING_LIST }?.let { "(separator: \"$it\")" }
            )
            aliases + syntax to details
        })
    }

    if (spec.groups.isNotEmpty()) {
        appendLine("\nOption Groups:")
        for (group in spec.groups) {
            val options = spec.options.filter { it.group == group.name }
            val positionals = spec.positionals.filter { it.group == group.name }
            val members = options.map { it.flagName() } + positionals.map { "<arg${it.index}>" }
            val fallback = options.firstOrNull { it.defaultValue != null }
            val rule = when {
                options.any { it.required && it.defaultValue == null } || positionals.any { it.required } -> "required"
                fallback != null -> "optional, default: ${fallback.flagName()}"
                group.required -> "required"
                else -> "optional"
            }
            appendLine("  ${group.name} ($rule): ${members.joinToString(", ")}")
            if (group.description.isNotBlank()) appendLine("    ${group.description}")
            appendLine("    Only one input can be used at a time.")
        }
    }

    if (spec.positionals.isNotEmpty()) {
        appendLine("\nArguments:")
        appendRows(spec.positionals.map { value ->
            val label = "<arg${value.index}> ${value.name} (${typeLabel(value.kind, value.kotlinType)})"
            val details = inputDetails(
                value.description, value.required, value.minimum, value.maximum, value.enumNames
            )
            label to details
        })
    }
}

private fun OptionSpec.flagName(): String = longName?.let { "--$it" } ?: "-$shortName"

private fun typeLabel(kind: InputKind, type: KClass<*>): String =
    if (kind == InputKind.STRING_LIST) "String[]" else type.simpleName ?: "value"

private fun inputDetails(
    description: String,
    required: Boolean,
    minimum: Int?,
    maximum: Int?,
    choices: List<String>?
): List<String> = listOfNotNull(
    description.takeIf { it.isNotBlank() },
    if (required) "(required)" else "(optional)",
    if (minimum != null && maximum != null) "(range: $minimum..$maximum)" else null,
    choices?.let { "(choices: ${it.joinToString(", ")})" }
)

private fun StringBuilder.appendRows(rows: List<Pair<String, List<String>>>) {
    val width = rows.maxOf { it.first.length }.coerceAtMost(32)
    for ((label, details) in rows) {
        val longLabel = label.length > width
        val indent = if (longLabel) "    " else " ".repeat(width + 4)
        if (longLabel) appendLine("  $label")
        append(if (longLabel) indent else "  ${label.padEnd(width)}  ")
        var column = indent.length
        for (detail in details) {
            if (column > indent.length && column + 1 + detail.length > 96) {
                appendLine()
                append(indent)
                column = indent.length
            } else if (column > indent.length) {
                append(' ')
                column++
            }
            append(detail)
            column += detail.length
        }
        appendLine()
    }
}
