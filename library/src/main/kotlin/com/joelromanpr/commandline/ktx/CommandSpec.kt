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

import com.joelromanpr.commandline.ktx.annotations.Application
import com.joelromanpr.commandline.ktx.annotations.ConfigFile
import com.joelromanpr.commandline.ktx.annotations.EnvVar
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.OptionGroup
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value
import java.lang.reflect.Modifier
import java.math.BigDecimal
import java.util.Collections
import kotlin.reflect.KClass
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty1
import kotlin.reflect.KVisibility
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

/** The JSON-compatible shape of an annotated property. */
public enum class InputKind {
    STRING,
    INTEGER,
    NUMBER,
    BOOLEAN,
    STRING_LIST,
    CUSTOM
}

/** A named command-line input, ordered by its canonical name in [CommandSpec.options]. */
public data class OptionSpec(
    public val propertyName: String,
    public val longName: String?,
    public val shortName: Char?,
    public val kind: InputKind,
    public val kotlinType: KClass<*>,
    public val required: Boolean,
    public val description: String,
    public val defaultValue: String?,
    public val environmentVariable: String?,
    public val group: String?,
    public val separator: String?,
    public val minimum: Int?,
    public val maximum: Int?,
    public val sensitive: Boolean
) {
    /** The stable key used for structured input and schema export. */
    public val name: String get() = longName ?: shortName.toString()

    /** Exact native enum names in declaration order, or null for other inputs. */
    public val enumNames: List<String>? get() = enumNames(kind, kotlinType)
}

/** A positional input, ordered by [index] in [CommandSpec.positionals]. */
public data class PositionalSpec(
    public val propertyName: String,
    public val index: Int,
    public val kind: InputKind,
    public val kotlinType: KClass<*>,
    public val required: Boolean,
    public val description: String,
    public val group: String?,
    public val minimum: Int?,
    public val maximum: Int?
) {
    /** The stable key used for structured input and schema export. */
    public val name: String get() = propertyName

    /** Exact native enum names in declaration order, or null for other inputs. */
    public val enumNames: List<String>? get() = enumNames(kind, kotlinType)
}

private fun enumNames(kind: InputKind, type: KClass<*>): List<String>? =
    if (kind == InputKind.STRING) type.java.enumConstants?.map { (it as Enum<*>).name } else null

internal fun KClass<*>.enumConstant(value: String): Any? =
    java.enumConstants?.firstOrNull { (it as Enum<*>).name == value }

/** A mutually exclusive group declared on the command class. */
public data class GroupSpec(
    public val name: String,
    public val required: Boolean,
    public val description: String,
    public val members: List<String>
)

/**
 * Immutable description of one annotated command. Parsing, help, and tool adapters can share
 * these names and constraints instead of inspecting annotations independently.
 */
public class CommandSpec<T : Any> private constructor(
    public val commandClass: KClass<T>,
    public val applicationName: String?,
    public val applicationDescription: String?,
    public val configFile: String?,
    public val options: List<OptionSpec>,
    public val positionals: List<PositionalSpec>,
    public val groups: List<GroupSpec>,
    public val applicationVersion: String?,
    public val strictConfig: Boolean,
    internal val properties: Map<String, KProperty1<T, *>>,
    private val converterSchemas: Map<KClass<*>, Map<String, Any?>>
) {
    internal val binding: ConstructorBinding<T>? =
        if (properties.values.any { it !is KMutableProperty1<*, *> }) {
            ConstructorBinding(requireNotNull(commandClass.primaryConstructor))
        } else null

    internal val aliases: Map<String, OptionSpec> = buildMap {
        for (option in options) {
            option.shortName?.let { put("-$it", option) }
            option.longName?.let { put("--$it", option) }
        }
    }
    internal val optionNames: Set<String> = options.map { it.name }.toSet()
    internal val inputNames: Set<String> = optionNames + positionals.map { it.name }

    public companion object {
        /** Compile and validate a command definition before accepting any input. */
        public fun <T : Any> from(
            commandClass: KClass<T>,
            converterTypes: Set<KClass<*>> = emptySet()
        ): CommandSpec<T> = compile(commandClass, converterTypes, emptyMap())

        internal fun <T : Any> compile(
            commandClass: KClass<T>,
            converterTypes: Set<KClass<*>>,
            converterSchemas: Map<KClass<*>, Map<String, Any?>>
        ): CommandSpec<T> {
            val declaredGroups = commandClass.annotations.filterIsInstance<OptionGroup>()
                .sortedBy { it.name }
            require(declaredGroups.map { it.name }.distinct().size == declaredGroups.size) {
                "Option group names must be unique"
            }
            require(declaredGroups.none { it.name.isBlank() }) { "Option group names must not be blank" }
            val groupNames = declaredGroups.map { it.name }.toSet()

            val options = mutableListOf<OptionSpec>()
            val positionals = mutableListOf<PositionalSpec>()
            val properties = mutableMapOf<String, KProperty1<T, *>>()
            val inputs = commandClass.memberProperties.sortedBy { it.name }.filter {
                it.findAnnotation<Option>() != null || it.findAnnotation<Value>() != null
            }
            val binding = if (inputs.any { it !is KMutableProperty1<*, *> }) {
                val constructor = commandClass.primaryConstructor
                require(
                    commandClass.isData && Modifier.isPublic(commandClass.java.modifiers) &&
                        constructor != null && constructor.visibility == KVisibility.PUBLIC
                ) {
                    "Read-only inputs require a JVM-public data class with a public primary constructor"
                }
                val annotated = inputs.map { it.name }.toSet()
                for (parameter in constructor.parameters) {
                    require(parameter.isOptional || parameter.name in annotated) {
                        "Constructor parameter '${parameter.name}' needs an input annotation or a Kotlin default"
                    }
                }
                ConstructorBinding(constructor)
            } else null
            val aliases = mutableSetOf<String>()
            val positions = mutableSetOf<Int>()
            for (property in inputs) {
                val option = property.findAnnotation<Option>()
                val value = property.findAnnotation<Value>()
                require(option == null || value == null) {
                    "Property '${property.name}' cannot be both an option and a positional value"
                }
                val parameter = binding?.parameters?.get(property.name)
                require(binding == null || parameter != null) {
                    "Annotated property '${property.name}' must be a primary constructor parameter"
                }
                val needsValue = parameter != null && !parameter.isOptional
                properties[property.name] = property
                val type = property.returnType.classifier as? KClass<*>
                    ?: throw IllegalArgumentException("Unsupported type on '${property.name}'")
                val kind = if (type in converterTypes) InputKind.CUSTOM else kindOf(property.returnType, type)
                val range = property.findAnnotation<Range>()
                require(range == null || kind == InputKind.INTEGER && type == Int::class) {
                    "@Range on '${property.name}' requires an Int property"
                }
                require(range == null || range.min <= range.max) {
                    "@Range on '${property.name}' has a minimum greater than its maximum"
                }
                if (option != null) {
                    val longName = option.longName.takeIf { it.isNotEmpty() }
                    val shortName = option.shortName.takeIf { it != '\u0000' }
                    require(longName != null || shortName != null) {
                        "Option '${property.name}' needs a short or long name"
                    }
                    require(longName == null || longName.matches(Regex("[A-Za-z][A-Za-z0-9-]*"))) {
                        "Option '${property.name}' has an invalid long name"
                    }
                    require(shortName == null || shortName.isLetter()) {
                        "Option '${property.name}' has an invalid short name"
                    }
                    listOfNotNull(longName?.let { "--$it" }, shortName?.let { "-$it" }).forEach {
                        require(aliases.add(it)) { "Duplicate option alias '$it'" }
                    }
                    val group = option.group.takeIf { it.isNotEmpty() }
                    require(group == null || group in groupNames) {
                        "Option '${property.name}' references undeclared group '$group'"
                    }
                    require(!option.sensitive || option.default.isEmpty()) {
                        "Sensitive option '${property.name}' cannot declare an annotation default"
                    }
                    if (option.default.isNotEmpty() && kind != InputKind.CUSTOM) {
                        require(validDefault(kind, type, option.default, range)) {
                            "Option '${property.name}' has an invalid annotation default"
                        }
                    }
                    options.add(
                        OptionSpec(
                            property.name, longName, shortName, kind, type, option.required || needsValue,
                            option.helpText, option.default.takeIf { it.isNotEmpty() },
                            property.findAnnotation<EnvVar>()?.name, group,
                            option.separator.takeIf { it.isNotEmpty() },
                            range?.min, range?.max, option.sensitive
                        )
                    )
                }
                if (value != null) {
                    require(value.index >= 0) { "Positional index on '${property.name}' must be non-negative" }
                    require(positions.add(value.index)) { "Duplicate positional index ${value.index}" }
                    val group = value.group.takeIf { it.isNotEmpty() }
                    require(group == null || group in groupNames) {
                        "Positional '${property.name}' references undeclared group '$group'"
                    }
                    positionals.add(
                        PositionalSpec(
                            property.name, value.index, kind, type, value.required || needsValue,
                            value.helpText, group, range?.min, range?.max
                        )
                    )
                }
            }
            val orderedOptions = options.sortedBy { it.name }
            val orderedPositionals = positionals.sortedBy { it.index }
            require(orderedPositionals.map { it.index } == orderedPositionals.indices.toList()) {
                "Positional indexes must be contiguous from zero"
            }
            require(orderedPositionals.dropWhile { it.required }.none { it.required }) {
                "Required positional values must precede optional values"
            }
            val structuredNames = (orderedOptions.map { it.name } + orderedPositionals.map { it.name })
            require(structuredNames.distinct().size == structuredNames.size) {
                "Structured input names must be unique across options and positionals"
            }
            val groups = declaredGroups.map { group ->
                val members = (orderedOptions.filter { it.group == group.name }.map { it.name } +
                    orderedPositionals.filter { it.group == group.name }.map { it.name }).sorted()
                require(members.isNotEmpty()) { "Option group '${group.name}' has no members" }
                require(orderedOptions.count { it.group == group.name && it.defaultValue != null } <= 1) {
                    "Option group '${group.name}' has more than one annotation default"
                }
                if (members.size > 1 && binding != null) {
                    val fallback = orderedOptions.firstOrNull { it.group == group.name && it.defaultValue != null }
                    require(fallback == null || binding.parameters.getValue(fallback.propertyName).isOptional) {
                        "Group fallback '${fallback?.name}' needs a Kotlin default when another member is selected"
                    }
                }
                val requiredOptions = orderedOptions.count {
                    it.group == group.name && it.required && it.defaultValue == null
                }
                val requiredPositionals = orderedPositionals.count { it.group == group.name && it.required }
                require(requiredOptions + requiredPositionals <= 1) {
                    "Option group '${group.name}' cannot require multiple mutually exclusive inputs"
                }
                GroupSpec(group.name, group.required, group.helpText, Collections.unmodifiableList(members))
            }
            val app = commandClass.findAnnotation<Application>()
            val config = commandClass.findAnnotation<ConfigFile>()
            return CommandSpec(
                commandClass, app?.name, app?.description, config?.path,
                Collections.unmodifiableList(orderedOptions),
                Collections.unmodifiableList(orderedPositionals),
                Collections.unmodifiableList(groups),
                app?.version, config?.strict == true, Collections.unmodifiableMap(properties), converterSchemas
            )
        }

        private fun validDefault(kind: InputKind, type: KClass<*>, value: String, range: Range?): Boolean = when (kind) {
            InputKind.STRING -> type == String::class || type.enumConstant(value) != null
            InputKind.STRING_LIST -> true
            InputKind.INTEGER -> if (type == Long::class) value.toLongOrNull() != null else {
                value.toIntOrNull()?.let { number -> range == null || number in range.min..range.max } ?: false
            }
            InputKind.NUMBER -> when (type) {
                BigDecimal::class -> value.toBigDecimalOrNull() != null
                Float::class -> parseFloat(value) != null
                else -> value.toDoubleOrNull()?.isFinite() == true
            }
            InputKind.BOOLEAN -> value.toBooleanStrictOrNull() != null
            InputKind.CUSTOM -> false
        }

        private fun kindOf(type: kotlin.reflect.KType, classifier: KClass<*>): InputKind = when (classifier) {
            String::class -> InputKind.STRING
            Int::class, Long::class -> InputKind.INTEGER
            Double::class, Float::class, BigDecimal::class -> InputKind.NUMBER
            Boolean::class -> InputKind.BOOLEAN
            List::class -> {
                require(type.arguments.singleOrNull()?.type?.classifier == String::class) {
                    "Only List<String> is supported for annotated inputs"
                }
                InputKind.STRING_LIST
            }
            else -> if (classifier.java.isEnum) {
                require(classifier.java.enumConstants.isNotEmpty()) { "Enum inputs must declare at least one constant" }
                InputKind.STRING
            } else InputKind.CUSTOM
        }
    }

    /**
     * Export an object-root JSON Schema for structured callers. An entry in [customTypeSchemas]
     * overrides the schema provided by a schema-aware converter.
     */
    public fun toJsonSchema(
        customTypeSchemas: Map<KClass<*>, Map<String, Any?>> = emptyMap()
    ): Map<String, Any?> {
        require(options.none { it.kind == InputKind.CUSTOM && it.defaultValue != null }) {
            "Custom converter defaults cannot be represented safely in JSON Schema"
        }
        val properties = linkedMapOf<String, Any?>()
        for (option in options) {
            val schema = valueSchema(option.kind, option.kotlinType, option.description,
                option.minimum, option.maximum, customTypeSchemas)
            properties[option.name] = schema
        }
        for (positional in positionals) {
            properties[positional.name] = valueSchema(
                positional.kind, positional.kotlinType, positional.description,
                positional.minimum, positional.maximum, customTypeSchemas
            )
        }
        val result = linkedMapOf<String, Any?>(
            "\$schema" to "https://json-schema.org/draft/2020-12/schema",
            "type" to "object",
            "properties" to properties,
            "additionalProperties" to false
        )
        applicationDescription?.takeIf { it.isNotBlank() }?.let { result["description"] = it }
        val required = (options.filter { it.required && it.defaultValue == null }.map { it.name } +
            positionals.filter { it.required }.map { it.name }).distinct().sorted()
        if (required.isNotEmpty()) result["required"] = required
        val groupRules = mutableListOf<Map<String, Any?>>()
        for (group in groups) {
            val hasDefaultMember = options.any { it.name in group.members && it.defaultValue != null }
            if (group.required && !hasDefaultMember) {
                groupRules.add(mapOf("oneOf" to group.members.map { member -> mapOf("required" to listOf(member)) }))
            } else {
                for (left in group.members.indices) {
                    for (right in left + 1 until group.members.size) {
                        groupRules.add(mapOf("not" to mapOf("required" to listOf(group.members[left], group.members[right]))))
                    }
                }
            }
        }
        if (groupRules.isNotEmpty()) result["allOf"] = groupRules
        return freezeSchema(result)
    }

    private fun valueSchema(
        kind: InputKind,
        kotlinType: KClass<*>,
        description: String,
        minimum: Int?,
        maximum: Int?,
        customTypeSchemas: Map<KClass<*>, Map<String, Any?>>
    ): Map<String, Any?> {
        val schema: MutableMap<String, Any?> = when (kind) {
            InputKind.STRING -> linkedMapOf("type" to "string")
            InputKind.INTEGER -> linkedMapOf("type" to "integer")
            InputKind.NUMBER -> linkedMapOf("type" to "number")
            InputKind.BOOLEAN -> linkedMapOf("type" to "boolean")
            InputKind.STRING_LIST -> linkedMapOf("type" to "array", "items" to mapOf("type" to "string"))
            InputKind.CUSTOM -> {
                val custom = customTypeSchemas[kotlinType] ?: converterSchemas[kotlinType]
                    ?: throw IllegalArgumentException("No JSON Schema supplied for custom type '${kotlinType.qualifiedName}'")
                require(custom["type"] == "string") {
                    "Custom converter schema for '${kotlinType.qualifiedName}' must have type string"
                }
                custom.toMutableMap()
            }
        }
        if (description.isNotBlank()) schema["description"] = description
        enumNames(kind, kotlinType)?.let { schema["enum"] = it }
        when {
            kind == InputKind.INTEGER && kotlinType == Long::class -> {
                schema["minimum"] = Long.MIN_VALUE
                schema["maximum"] = Long.MAX_VALUE
            }
            kind == InputKind.INTEGER -> {
                schema["minimum"] = minimum ?: Int.MIN_VALUE
                schema["maximum"] = maximum ?: Int.MAX_VALUE
            }
            kind == InputKind.NUMBER && kotlinType == Float::class -> {
                schema["minimum"] = -floatLimit.toDouble()
                schema["maximum"] = floatLimit.toDouble()
            }
        }
        return schema
    }
}

@Suppress("UNCHECKED_CAST")
internal fun freezeSchema(schema: Map<String, Any?>): Map<String, Any?> =
    freeze(schema) as Map<String, Any?>

private fun freeze(value: Any?): Any? = when (value) {
    is Map<*, *> -> {
        val copy = linkedMapOf<String, Any?>()
        value.forEach { (key, item) -> copy[key as String] = freeze(item) }
        Collections.unmodifiableMap(copy)
    }
    is Collection<*> -> Collections.unmodifiableList(value.map(::freeze))
    else -> if (value != null && value.javaClass.isArray) {
        val size = java.lang.reflect.Array.getLength(value)
        Collections.unmodifiableList(List(size) { freeze(java.lang.reflect.Array.get(value, it)) })
    } else value
}
