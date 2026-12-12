---
name: commandline-ktx
description: Use commandline-ktx to implement or test Kotlin/JVM command inputs shared by a CLI, typed jobs, and MCP tools. Also use for the local greet tool demo.
---

# Use commandline-ktx

## Try the tool in this repository

From the commandline-ktx checkout with JDK 17, build the local launcher once. Run the following commands from the repository root.

```sh
./gradlew -q :demo:installDist
demo/build/install/demo/bin/demo agent describe
printf '%s\n' '{"name":"Ada","count":2}' | demo/build/install/demo/bin/demo agent call
```

Read the descriptor before calling. Send a single JSON arguments object on stdin, then close it. Use a JSON encoder for dynamic values. The demo runs one local call per process. An MCP server or credentials are unnecessary.

Check `isError` even when the process exits successfully. On success, read `structuredContent.messages`. The example returns two copies of `Hello, Ada!`. Try `"count": 0` and verify an error with no structured result. For a validation error, decode the JSON in `content[0].text` and inspect `errors`. Malformed JSON gets a plain text diagnostic. Compare with `demo/build/install/demo/bin/demo --name Ada --count 2`.

## Integrate a command into another project

Inspect the target JVM module, existing build conventions and operation first. Keep its current behavior and reuse its handler. For Kotlin/JVM 17 with Maven Central, use `implementation("io.github.joelromanpr:commandline-ktx:2.2.0")`. If the project needs an MCP tool, `io.github.joelromanpr:commandline-ktx-mcp-bridge:2.2.0` includes the core transitively. Match versions if declaring both.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range

data class Greet(
    @Option(longName = "name") val name: String,
    @Option(longName = "count", default = "1") @Range(min = 1, max = 5) val count: Int
)

val parser = Parser.Default
val cli = parser.parseArguments<Greet>(arrayOf("--name", "Ada", "--count", "2"))
val job = parser.parseStructured<Greet>(mapOf("name" to "Ada", "count" to 2))
val schema = parser.describe<Greet>().toJsonSchema()
```

- Use a public data class with a public primary constructor. A parameter without a default needs a value. For positionals use `@Value(index = 0)` from the annotations package.
- Decode JSON into typed fields. Use the long option name without leading dashes, or the positional property name. A number like `2` differs from the string `"2"`. Structured calls ignore ambient config files and environment variables.
- Import `com.joelromanpr.commandline.ktx.core.ParserResult`. Run the operation only for `ParserResult.Parsed`. For `ParserResult.NotParsed`, return the errors to the caller. Use `parser.generateHelpText<Greet>()` for help.

For MCP, import `com.joelromanpr.commandline.ktx.mcp.mcpTool`. Advertise the descriptor through the existing host. It owns transport, authorization and confirmation of side effects.

```kotlin
val tool = parser.mcpTool<Greet>("greet", "Make a greeting")
val descriptor = tool.descriptor()
val response = tool.invoke(mapOf("name" to "Ada")) { input ->
    List(input.count) { "Hello, ${input.name}!" }
}
```

Handle `McpInvocationResult.Success` and `McpInvocationResult.InvalidArguments` from the same package. For a custom input, register a `SchemaAwareTypeConverter` from `com.joelromanpr.commandline.ktx.converters` with a string schema. The converter must enforce its own constraints.

Test equivalent CLI and structured inputs, missing fields, wrong types and boundary values. Check that invalid input skips the operation. Run the target project's checks and report what passed.
