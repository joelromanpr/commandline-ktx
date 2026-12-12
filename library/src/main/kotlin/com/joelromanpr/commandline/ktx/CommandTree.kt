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
import kotlin.reflect.KClass

/** The exact registered path and its parsed input. The executable name is excluded from [path]. */
public data class CommandMatch<out T : Any>(public val path: String, public val value: T)

/**
 * Dispatch command paths such as `users create` to annotated input classes.
 * Each path consists of space-separated command names. Options and positionals follow the path.
 * Intermediates are namespaces. A leaf cannot also be a namespace.
 */
public class CommandTree<T : Any>(
    public val name: String,
    commands: Map<String, KClass<out T>>,
    private val parser: Parser = Parser.Default
) {
    private val root = CommandNode<T>("")

    init {
        checkCommandName(name)
        require(commands.isNotEmpty()) { "Register at least one command" }
        for ((path, type) in commands.toSortedMap()) {
            var node = root
            for (word in path.split(' ')) {
                checkCommandName(word)
                require(node.spec == null) { "Command '${node.path}' cannot also contain subcommands" }
                node = node.children.getOrPut(word) { CommandNode("${node.path} $word".trimStart()) }
            }
            node.spec = parser.describe(type)
        }
    }

    /** Parse argv without the executable name. Token indexes refer to the original argv. */
    public fun parseArguments(args: Array<String>): ParserResult<CommandMatch<T>> {
        var node = root
        var depth = 0
        while (node.spec == null) {
            val next = args.getOrNull(depth) ?: return missingCommand()
            node = node.children[next] ?: return unknownCommand(node, depth)
            depth++
        }
        val type = checkNotNull(node.spec).commandClass
        return match(node.path, parser.parseArguments(type, args.copyOfRange(depth, args.size)), depth)
    }

    /** Parse one exact path and a typed map without reading ambient configuration. */
    public fun parseStructured(path: String, values: Map<String, Any?>): ParserResult<CommandMatch<T>> {
        val node = find(path) { return unknownCommand(it) }
        val spec = node.spec ?: return missingCommand()
        return match(path, parser.parseStructured(spec.commandClass, values), 0)
    }

    /** Return one leaf's input definition for schema export. Throws for incomplete or unknown paths. */
    public fun describe(path: String): CommandSpec<out T> =
        requireNotNull(lookup(path).spec) { "Expected a registered leaf command" }

    /** List child commands, or render the selected leaf's help with its full invocation path. */
    public fun generateHelpText(path: String = ""): String {
        val node = lookup(path)
        val invocation = if (path.isEmpty()) name else "$name $path"
        val spec = node.spec
        if (spec != null) return formatHelp(spec, invocation)
        return buildString {
            appendLine("Usage: $invocation <command>")
            appendLine()
            appendLine("Commands:")
            for ((word, child) in node.children) {
                val description = child.spec?.applicationDescription?.takeIf { it.isNotBlank() }
                val suffix = if (child.spec == null) " <command>" else description?.let { "  $it" }.orEmpty()
                appendLine("  $word$suffix")
            }
        }
    }

    /** Generate a script that offers the next path segment or the selected leaf's options. */
    public fun generateCompletionScript(shell: Shell): String = completionScript(name, root, shell)

    private fun lookup(path: String): CommandNode<T> =
        find(path) { throw IllegalArgumentException("Unknown command path") }

    private inline fun find(path: String, onUnknown: (CommandNode<T>) -> Nothing): CommandNode<T> {
        var node = root
        if (path.isEmpty()) return node
        for (word in path.split(' ')) node = node.children[word] ?: onUnknown(node)
        return node
    }

    private fun missingCommand(): ParserResult<Nothing> =
        ParserResult.NotParsed(listOf(ParseError.MissingRequired("command")))

    private fun unknownCommand(node: CommandNode<T>, index: Int? = null): ParserResult<Nothing> {
        val reason = if (node.children.isEmpty()) {
            "Command '${node.path}' has no subcommands."
        } else {
            "Expected one of ${node.children.keys.joinToString()}."
        }
        val error = ParseError.ValidationFailed("command", reason)
        if (index != null) error.atToken(index)
        return ParserResult.NotParsed(listOf(error))
    }

    private fun match(path: String, result: ParserResult<T>, offset: Int): ParserResult<CommandMatch<T>> =
        when (result) {
            is ParserResult.Parsed -> ParserResult.Parsed(CommandMatch(path, result.value)).withSources(result.sources)
            is ParserResult.NotParsed -> {
                for (error in result.errors) error.tokenIndex?.let { error.atToken(it + offset) }
                ParserResult.NotParsed(result.errors)
            }
        }
}

internal class CommandNode<T : Any>(val path: String, var spec: CommandSpec<out T>? = null) {
    val children = sortedMapOf<String, CommandNode<T>>()
}

private val commandName = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

internal fun checkCommandName(name: String) {
    require(commandName.matches(name)) { "Invalid command name. Use ASCII letters, digits, dots, dashes and underscores." }
}
