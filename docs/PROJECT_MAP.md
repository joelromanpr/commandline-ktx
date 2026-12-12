# Project map and improvement opportunities

## What this project does

`commandline-ktx` maps command-line arguments to Kotlin properties annotated with `@Option` and `@Value`. It returns `ParserResult.Parsed` or `ParserResult.NotParsed`; the caller chooses how to display help and errors. The parser can use config files, environment variables, annotation defaults, and custom `TypeConverter` instances.

The library compiles annotations into a deterministic `CommandSpec`, exports an object-root JSON Schema, and validates a typed `Map<String, Any?>` through `parseStructured`. The optional `mcp-bridge` module turns that command definition into MCP tool descriptor fields and validates arguments before a host-provided handler runs. It can also check structured responses against an output model.

## Layout and runtime

| Module | Purpose | Publication |
| --- | --- | --- |
| `library` | Parser, annotations, converter interface, command specification, and result/error types | `io.github.joelromanpr:commandline-ktx` |
| `mcp-bridge` | Thin tool descriptor and invocation adapter, without an MCP server or SDK | `io.github.joelromanpr:commandline-ktx-mcp-bridge` |
| `demo` | Greeting example and nested text commands | Not published |
| `benchmarks` | Forked JVM benchmarks for parsing, metadata and schema export | Not published |

The public core API lives under `library/src/main/kotlin/com/joelromanpr/commandline/ktx/`. Tests are in `library/src/test/kotlin/commandline/ktx/`; the bridge has its own tests. Java 17 is the target toolchain, and published modules use Kotlin explicit API mode. Reflection and parsing are synchronous.

## Command behavior

1. `Parser.describe<T>()` inspects and validates the annotated class. Each parser caches the definition and property bindings per class. Each call creates a new command instance and tracks its own results. Named options are ordered by canonical name and positional values by index. Duplicate aliases/indexes, unknown group references and invalid built-in annotation defaults fail schema validation.
2. `parseArguments` scans argv, converts values, applies fallbacks, checks required inputs and mutually exclusive groups, and returns a result. Named and positional group members must explicitly declare `group = "name"`; a class-level `@OptionGroup` declares the group and whether one member is required.
3. CLI values take priority over config file values, environment variables, annotation defaults, and property initial values. Config file paths resolve against the process working directory. `--` ends option scanning; an option can use `--name=value`; negative numbers are accepted for numeric inputs. Extra positional tokens are errors.
4. `parseStructured` accepts typed values keyed by canonical long names (or short names where no long name exists) and positional property names. It rejects unknown fields and invalid types. It applies annotation defaults and property initial values, but does not read config or environment state.
5. A successful `ParserResult.Parsed.sources` records the source of each supplied property. Initial property values do not appear in this map. Errors expose stable codes and field names; CLI token errors can include a zero-based index. A sensitive option redacts rejected values from diagnostics.

Source precedence applies to the whole exclusive group. A configured member displaces another member's environment value or annotation default. Two members at the winning priority conflict. An invalid higher-priority input reports an error and blocks lower-priority alternatives. A group cannot contain two inputs that each require an explicit value.

Use `--token=-value` when a sensitive string starts with a dash. A separate unrecognized flag after a sensitive option is rejected and masked. A custom Boolean converter expects an explicit string, either `--flag yes` or `--flag=yes`.

## Construction and routing

Mutable commands keep the no-argument construction and setter path. An annotated `val` selects primary constructor binding for a Kotlin data class. Make the class and its primary constructor public, put all annotated fields on its parameters and give any unannotated parameters Kotlin defaults. Parameters without defaults require a value. A nullable type alone does not supply a default. For an optional field, use a Kotlin default such as `null`. Explicit structured nulls remain invalid.

The parser resolves CLI sources or structured fields before invoking the constructor. Omitted optional parameters retain Kotlin defaults, including defaults derived from other parameters. Annotation defaults take priority over Kotlin defaults. Give a grouped fallback a Kotlin default if another member can suppress it. A throwing constructor yields `INITIALIZATION_FAILED` without exposing exception text.

[CommandTree](COMMANDS.md) selects an exact leaf before parsing its fields. Each leaf uses the same parser, help and schema rules as a standalone command. Help can list child commands. Generated Bash, Fish and Zsh scripts suggest paths and options without reading environment or configuration values.

## Input types

| Kotlin input | Structured value and schema | CLI behavior |
| --- | --- | --- |
| `String`, `Boolean`, `List<String>` | String, Boolean or array of strings | Boolean flags support `--verbose=false`. Lists split on their declared separator. |
| Enum | String matching an exact constant name in the schema's `enum` list | Uses the case-sensitive name even if the enum overrides `toString()`. |
| `Int`, `Long` | Exact whole number, including `2.0`, within signed 32-bit or 64-bit limits | Signed integer text. `@Range` applies to `Int` only. |
| `Float`, `Double` | Finite number within the target type's limits | Decimal or scientific notation. |
| `java.math.BigDecimal` | Number. Decode JSON directly to `BigDecimal` to preserve decimal scale and precision. | Decimal text converts directly without passing through `Double`. |

Structured numeric fields reject numeric strings. A converter registered for a built-in type or enum takes precedence and accepts strings. The parser copies the converter registry at construction. Reused converter instances must be safe for concurrent calls if the application shares a parser across threads.

`CommandSpec.toJsonSchema()` exports built-in types, enum choices, integer bounds, required fields and group rules with `additionalProperties: false`. Annotation defaults remain in the command metadata. Custom schemas can come from `SchemaAwareTypeConverter` or an explicit export argument, which takes precedence. Both require a string root. The converter enforces its own constraints. Export rejects custom converter defaults.

## Configuration

The CLI reads the optional file on every call. It trims each key and value, skips blank lines and whole-line `#` comments, and splits at the first `=`. Later equals signs and inline `#` characters are literal. Use the long option name when available, otherwise the short name, without leading dashes.

The default mode ignores malformed or unknown entries and uses the last occurrence of a key. `@ConfigFile("settings.properties", strict = true)` rejects malformed lines, empty or unknown keys and duplicates even when CLI arguments override a key. Errors identify one-based line numbers without echoing line contents. Missing files allow fallback in both modes.

## Remaining limitations and useful contributions

These are candidate issues, not promises. Add a behavior test for a parser change and update public docs when behavior changes.

| Area | Current boundary | Useful next step |
| --- | --- | --- |
| Command shapes | Constructor binding uses publicly accessible data classes with public primary constructors. | Consider factories if a real use case needs another construction path. |
| Custom types | Arbitrary schema keywords are descriptive. | Test each converter against examples of accepted and rejected strings. |
| Structured results | The optional output wrapper accepts built-in field types and lists of strings. The host owns transport, authentication and execution. | Keep these in applications or a separate optional adapter where a concrete use case justifies them. |
| Configuration | The reader treats backslashes and quotes literally. | Keep compatibility with existing files if adding escaping. |
| Help and discovery | Completion scripts use static metadata. | Consider dynamic suggestions only with explicit host control. |

## Contribution and release path

Everyone starts from current `main`, works on a short-lived topic branch or fork, and opens a pull request to `main`. CI runs `verify`; contributors can run `./gradlew spotlessCheck build` locally. Merging a pull request does not publish. A maintainer updates both published module versions in a release pull request, merges after verification, then tags the merged commit to start publication. See [CONTRIBUTING.md](../CONTRIBUTING.md) for commands and release policy.
