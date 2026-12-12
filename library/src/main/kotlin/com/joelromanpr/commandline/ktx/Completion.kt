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

/** Supported targets for static shell completion. */
public enum class Shell { BASH, ZSH, FISH }

/** Generate completion for a standalone annotated command under the supplied executable name. */
public fun CommandSpec<*>.generateCompletionScript(command: String, shell: Shell): String =
    completionScript(command, CommandNode("", this), shell)

internal fun completionScript(name: String, root: CommandNode<*>, shell: Shell): String {
    checkCommandName(name)
    val id = name.replace("_", "_5f").replace(".", "_2e").replace("-", "_2d")
    return Completion(name, "__commandline_$id", shell).render(root)
}

// Only validated names, aliases and simple enum identifiers enter generated shell source.
// Descriptions, configuration, arbitrary schemas and default values are never interpolated.
private val safeChoice = Regex("[A-Za-z0-9_][A-Za-z0-9_.-]*")

private class Completion(private val name: String, private val function: String, private val shell: Shell) {
    private val fish = shell == Shell.FISH
    private val bash = shell == Shell.BASH
    private val transitions = mutableListOf<Pair<String, String>>()
    private val previous = mutableListOf<Pair<String, String>>()
    private val current = mutableListOf<Pair<String, String>>()
    private val splitValues = mutableListOf<Pair<String, String>>()

    private fun candidates(words: Collection<String>): String {
        val items = words.joinToString(" ") { "'$it'" }
        return if (fish) "set candidates $items".trimEnd() else "candidates=($items)"
    }

    private fun collect(node: CommandNode<*>) {
        val path = node.path
        val spec = node.spec
        if (spec == null) {
            for ((word, child) in node.children) {
                val assignment = if (fish) "set route '${child.path}'" else "route='${child.path}'"
                transitions.add("$path:$word" to assignment)
            }
            transitions.add("$path:*" to "return 0")
            previous.add("$path:*" to candidates(node.children.keys))
            node.children.values.forEach(::collect)
            return
        }
        for ((alias, option) in spec.aliases) {
            val choices = when {
                option.sensitive -> emptyList()
                option.kind == InputKind.BOOLEAN -> listOf("true", "false")
                else -> option.enumNames.orEmpty().filter(safeChoice::matches)
            }
            if (option.kind != InputKind.BOOLEAN) previous.add("$path:$alias" to candidates(choices))
            if (choices.isNotEmpty()) {
                current.add("$path:$alias=*" to candidates(choices.map { "$alias=$it" }))
                splitValues.add("$path:$alias" to candidates(choices))
            }
        }
        previous.add("$path:*" to candidates(spec.aliases.keys))
    }

    private fun StringBuilder.cases(variable: String, rules: List<Pair<String, String>>, indent: String) {
        if (rules.isEmpty()) return
        val subject = "\"\$route:\$$variable\""
        appendLine(indent + if (fish) "switch $subject" else "case $subject in")
        for ((pattern, action) in rules) {
            if (fish) {
                appendLine("$indent    case '$pattern'")
                appendLine("$indent        $action")
            } else {
                val match = if (pattern.endsWith('*')) "'${pattern.dropLast(1)}'*" else "'$pattern'"
                appendLine("$indent    $match) $action ;;")
            }
        }
        appendLine(indent + if (fish) "end" else "esac")
    }

    fun render(root: CommandNode<*>): String = buildString {
        collect(root)
        if (fish) {
            appendLine("function $function")
            appendLine("    set -l route ''")
            appendLine("    set -l previous ''")
            appendLine("    set -l current (commandline -ct)")
            appendLine("    set -l candidates")
            appendLine("    for word in (commandline -opc)[2..-1]")
            appendLine("        test \"\$word\" = --; and return 0")
        } else {
            appendLine("$function() {")
            appendLine("    local route='' previous='' word i")
            appendLine("    local -a candidates")
            if (bash) {
                // Bash normally splits --option=value into three completion words.
                appendLine("    COMPREPLY=()")
                appendLine("    local split=0")
                appendLine("    local current=\"\${COMP_WORDS[COMP_CWORD]}\" item")
                appendLine("    for ((i=1; i<COMP_CWORD; i++)); do")
                appendLine("        word=\"\${COMP_WORDS[i]}\"")
                appendLine("        if [[ \"\$word\" == '=' && \"\$previous\" == -* ]]; then split=1; continue; fi")
                appendLine("        split=0")
            } else {
                appendLine("    local current=\"\${words[CURRENT]}\"")
                appendLine("    for ((i=2; i<CURRENT; i++)); do")
                appendLine("        word=\"\${words[i]}\"")
            }
            appendLine("        [[ \"\$word\" == -- ]] && return 0")
        }
        cases("word", transitions, "        ")
        appendLine(if (fish) "        set previous \"\$word\"" else "        previous=\"\$word\"")
        appendLine(if (fish) "    end" else "    done")
        cases("previous", previous, "    ")
        cases("current", current, "    ")
        when (shell) {
            Shell.BASH -> {
                // Some Readline versions keep the whole token but replace only the suffix.
                appendLine("    if [[ \"\$current\" == '=' ]]; then")
                appendLine("        split=1; current=''")
                appendLine("    elif [[ \"\$current\" == -*=* && \"\${COMP_WORDBREAKS-}\" == *'='* ]]; then")
                appendLine("        split=1; previous=\${current%%=*}; current=\${current#*=}")
                appendLine("    fi")
                appendLine("    if (( split )); then")
                appendLine("        candidates=()")
                cases("previous", splitValues, "        ")
                appendLine("    fi")
                appendLine("    for item in \"\${candidates[@]}\"; do")
                appendLine("        [[ \"\$item\" == \"\$current\"* ]] && COMPREPLY+=(\"\$item\")")
                appendLine("    done")
                appendLine("    return 0")
                appendLine("}")
                appendLine("complete -F $function '$name'")
            }
            Shell.ZSH -> {
                appendLine("    (( \${#candidates[@]} )) && compadd -- \"\${candidates[@]}\"")
                appendLine("}")
                appendLine("compdef $function '$name'")
            }
            Shell.FISH -> {
                appendLine("    for item in \$candidates")
                appendLine("        printf '%s\\n' \"\$item\"")
                appendLine("    end")
                appendLine("end")
                appendLine("complete -c '$name' -f -a '($function)'")
            }
        }
    }
}
