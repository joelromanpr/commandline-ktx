# Nested commands and shell completion

Run the [text demo](../demo/README.md) from the repository root with Java 17.

```bash
./gradlew -q :demo:textTools --args='text count --unit WORDS "hello from Kotlin"'
./gradlew -q :demo:textTools --args='text repeat --times 2 Hello'
./gradlew -q :demo:textTools --args='text repeat --help'
```

The first command prints `3`. The second prints `Hello` on two lines. Help shows the `--times` range of 1 to 10 and its default of 2.

## Register a command

This example uses the input classes from [TextCommands.kt](../demo/src/main/kotlin/commandline/ktx/demo/TextCommands.kt).

```kotlin
import com.joelromanpr.commandline.ktx.CommandTree
import com.joelromanpr.commandline.ktx.demo.TextCommand

val tools = CommandTree<TextCommand>("text-tools", mapOf(
    "text count" to TextCommand.Count::class,
    "text repeat" to TextCommand.Repeat::class
))

val cli = tools.parseArguments(arrayOf("text", "repeat", "-n", "2", "Hello"))
val job = tools.parseStructured("text repeat", mapOf("text" to "Hello", "times" to 2))
val help = tools.generateHelpText("text")
val schema = tools.describe("text repeat").toJsonSchema()
```

Both calls select `text repeat` and return the same typed input. Your application runs the operation. Structured calls use canonical field names and ignore config files and environment variables.

- Start each name with an ASCII letter or digit. Dots, dashes and underscores are also allowed after the first character.
- Register case-sensitive paths with one space between names. A path can be a parent like `text` or an operation like `text repeat`.
- In argv, omit the executable name and put options and positional values after the complete path. An unknown or incomplete path returns `ParserResult.NotParsed`.

## Enable shell completion

Run `./gradlew -q :demo:installDist` to build the `text-tools` launcher. From the repository root, run the two commands for your shell. The changes last for the current session. For Zsh, run `autoload -Uz compinit` followed by `compinit` if needed.

| Shell | Add the launcher to your path | Load completions |
| --- | --- | --- |
| Bash | `export PATH="$PWD/demo/build/install/demo/bin:$PATH"` | `source <(text-tools completion BASH)` |
| Zsh | `export PATH="$PWD/demo/build/install/demo/bin:$PATH"` | `source <(text-tools completion ZSH)` |
| Fish | `set -gx PATH "$PWD/demo/build/install/demo/bin" $PATH` | `text-tools completion FISH \| source` |

The script targets an executable named `text-tools`. Try Tab after `text-tools text co` or `text-tools text count -u WO`. Suggestions stop after `--`. Sensitive options expose only their flag names.

For your own tree, use `tools.generateCompletionScript(Shell.BASH)`. For a standalone command, import `com.joelromanpr.commandline.ktx.generateCompletionScript` and call `Parser.Default.describe<TextCommand.Count>().generateCompletionScript("count", Shell.BASH)`. Both return script text. Regenerate it when commands change.
