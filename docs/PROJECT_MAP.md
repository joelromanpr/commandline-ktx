# Parser reference and project map

One Kotlin/JVM 17 input class works with both terminal arguments and typed maps.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Value

data class Import(
    @Value(index = 0) val file: String,
    @Option(shortName = 'b', longName = "batch-size") val batchSize: Int = 100
)

val parser = Parser.Default
val cli = parser.parseArguments<Import>(arrayOf("data.csv", "-b", "50"))
val job = parser.parseStructured<Import>(mapOf("file" to "data.csv", "batch-size" to 50))
```

Both calls return a successful result containing `Import("data.csv", 50)`. Try the [greeting, text commands and local agent demo](../demo/README.md) or see [nested commands and shell completion](COMMANDS.md).

## Command behavior

| Rule | Terminal | Structured call |
| --- | --- | --- |
| Named option | `-b 50`, `--batch-size 50` or `--batch-size=50` | Use `batch-size`. Only use a short name when no long name exists. |
| Positional value | Supply in index order. Use `--` before a filename that starts with a dash. | Use the Kotlin property name, such as `file`. |
| Value priority, highest first | Arguments → config file → `@EnvVar` → annotation default → Kotlin default | Explicit fields → annotation default → Kotlin default |
| Invalid input | Unknown flags, missing values and extra positionals fail. | Unknown keys, explicit `null` and wrong types fail. |

**Success.** `ParserResult.Parsed` holds the command in `value`. The `sources` map uses Kotlin property names such as `batchSize`. Kotlin defaults have no entry.

**Failure.** `ParserResult.NotParsed.errors` gives a code, message and, when known, a field and zero-based token index. The parser never exits. Use `sensitive = true` to redact rejected option values. Pass dash-prefixed secrets as `--token=-value`.

## Define inputs

- **Mutable properties.** Use annotated `var` properties on a class with a no-argument constructor.
- **Immutable inputs.** For annotated `val` properties, use a public data class with a public primary constructor. Put all inputs in that constructor and give unannotated parameters Kotlin defaults. A nullable parameter still needs a value unless you supply a default such as `null`.
- **Positionals.** Start at zero, leave no gaps and put required inputs first.
- **Exclusive choices.** Declare one `@OptionGroup` on the class and set `group` on each member. Set `required = true` on the group to require a choice. A higher-priority member wins across the group. Ties and invalid winning values fail. A group may have one annotation default. Give that constructor parameter a Kotlin default too if another member can displace it.

## Input types

| Kotlin type | What to pass |
| --- | --- |
| `String`, `Boolean` | Use `--verbose` or `--verbose=false` for a flag. In a map, pass a Boolean directly. |
| `List<String>` | Set `separator = ","` for `--tags=a,b`. In a map, pass a list of strings. |
| Enum | Use the exact, case-sensitive constant name. |
| `Int`, `Long` | Signed integers within bounds. Maps accept whole numbers like `2.0` and reject numeric strings. `@Range` applies to `Int` only. |
| `Float`, `Double`, `BigDecimal` | Use finite numbers. Decode JSON directly to `java.math.BigDecimal` to preserve precision and scale. |

`parser.describe<Import>()` validates and caches the definition. Use `.toJsonSchema()` to export accepted fields, bounds, enum choices and group rules. Annotation defaults stay in the definition.

A registered `TypeConverter` overrides built-ins and receives strings, even for Booleans (`--flag=yes`). It must enforce its own constraints. Schema export requires `type: string` through `SchemaAwareTypeConverter` or an explicit override and rejects annotation defaults on custom inputs. See the [MCP bridge guide](../mcp-bridge/README.md) for tool registration and output validation.

## Configuration

`@ConfigFile("settings.properties")` reads an optional file relative to the process working directory on each CLI call. Use one `key=value` per line, such as `batch-size=50`. The reader trims both sides, skips blank lines and whole-line `#` comments, and splits at the first `=`. Quotes, backslashes and inline `#` are literal.

By default, malformed or unknown entries are ignored and the last duplicate wins. Add `strict = true` to report malformed lines, empty or unknown keys and duplicates by line number, even for keys overridden on the CLI. A missing file allows fallback in both modes.

## Source map

Find these files in the [core package](../library/src/main/kotlin/com/joelromanpr/commandline/ktx/).

| Task | Files |
| --- | --- |
| Change parsing or defaults | `Parser.kt`, `ConfigReader.kt`, `CommandValues.kt` |
| Change annotations, validation or schema | `annotations/`, `CommandSpec.kt`, `converters/` |
| Change routing, help or completion | `CommandTree.kt`, `HelpText.kt`, `Completion.kt` |

Add [behavior tests](../library/src/test/kotlin/commandline/ktx/) and run `./gradlew spotlessCheck build`. See [benchmarks and API checks](../benchmarks/README.md) and [contribution and release steps](../CONTRIBUTING.md).
