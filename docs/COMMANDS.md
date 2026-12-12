# Nested commands and shell completion

Define one input class for each operation. Register the command paths once so the CLI, structured callers, help and completion use the same names.

```kotlin
import com.joelromanpr.commandline.ktx.CommandTree
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.Shell
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.core.ParserResult
import com.joelromanpr.commandline.ktx.generateCompletionScript

sealed interface Request
enum class Role { ADMIN, MEMBER }

data class CreateUser(
    @Option(shortName = 'n', longName = "name", required = true) val name: String,
    @Option(shortName = 'r', longName = "role", default = "MEMBER") val role: Role
) : Request

data class ListUsers(
    @Option(longName = "limit", default = "20") val limit: Int
) : Request

val desk = CommandTree<Request>(
    "desk",
    mapOf("users create" to CreateUser::class, "users list" to ListUsers::class)
)

fun main(args: Array<String>) {
    when (val result = desk.parseArguments(args)) {
        is ParserResult.Parsed -> when (val request = result.value.value) {
            is CreateUser -> println("Create ${request.name} as ${request.role}")
            is ListUsers -> println("List up to ${request.limit} users")
        }
        is ParserResult.NotParsed -> result.errors.forEach { System.err.println(it.message) }
    }
}
```

For `desk users create -n Ada --role ADMIN`, the input to `main` starts with `users`. The match contains the path `users create` and the populated `CreateUser`. The application decides what to run. Parsing preserves value sources and zero-based token indexes in the original argument array.

A command name starts with an ASCII letter or digit and may also contain dots, dashes and underscores. Separate path segments with one space. Paths are case-sensitive. Register a path as either an operation or a parent of other operations. Options and positional values belong to the selected operation and follow the complete path. Pass a configured `Parser` as the third argument to share custom converters across operations.

## Help and structured calls

```kotlin
val overview = desk.generateHelpText()
val users = desk.generateHelpText("users")
val createHelp = desk.generateHelpText("users create")
val schema = desk.describe("users create").toJsonSchema()
val request = desk.parseStructured("users create", mapOf("name" to "Ada", "role" to "ADMIN"))
```

The application decides when to display help. Structured calls take an exact path and canonical field names. They ignore environment and file settings. Both parse methods return `ParserResult.NotParsed` for unknown or incomplete paths. Registration, help and schema lookup report invalid definitions or paths with `IllegalArgumentException`.

## Generate completion scripts

Generate the files from a trusted build of your application. The library returns script text and leaves installation to the caller.

```kotlin
fun writeCompletions() {
    for (shell in Shell.entries) {
        java.io.File("desk.${shell.name.lowercase()}").writeText(desk.generateCompletionScript(shell))
    }
}
```

Call `writeCompletions()` once to create `desk.bash`, `desk.zsh` and `desk.fish` in the current directory. A standalone command can use `Parser.Default.describe<CreateUser>().generateCompletionScript("create-user", Shell.BASH)` instead.

Load the matching file from that directory in the current shell.

| Shell | Command |
| --- | --- |
| Bash | `source ./desk.bash` |
| Zsh | Run `autoload -Uz compinit` followed by `compinit` if completion is not initialized, then `source ./desk.zsh`. |
| Fish | `source ./desk.fish` |

Try completing `desk users cr`, `desk users create --ro` and `desk users create -r AD`. Scripts offer subcommands, short and long options, simple enum names and attached Boolean values. A standalone `--` ends option suggestions. Sensitive options contribute flag names only. Arbitrary converter values, positional values, defaults, configuration and descriptions are excluded. Regenerate the scripts after changing the command definitions.
