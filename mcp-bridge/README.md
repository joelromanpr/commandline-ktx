# Use a Kotlin command as an MCP tool

The bridge gives your JVM host a tool descriptor and validates arguments before your handler runs. Your host provides the MCP server, transport, permissions and serialization.

[Run the local JSON demo](../demo/README.md#2-onboard-your-agent) · [Read the agent skill](../skills/commandline-ktx/SKILL.md)

## Install

The bridge includes the core library transitively. Add this dependency to a Kotlin/JVM 17 project with Maven Central enabled.

```kotlin
dependencies {
    implementation("io.github.joelromanpr:commandline-ktx-mcp-bridge:2.2.0")
}
```

## Register and call a tool

This example uses a typed map in place of a request decoded by your host.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.mcp.McpInvocationResult
import com.joelromanpr.commandline.ktx.mcp.mcpTool
import com.joelromanpr.commandline.ktx.mcp.withOutputSchema

data class Greet(@Option(longName = "name") val name: String)

val tool = Parser.Default.mcpTool<Greet>("greet", "Greet someone by name")
val descriptor = tool.descriptor()

fun main() {
    val result = tool.invoke(mapOf("name" to "Ada")) { "Hello, ${it.name}!" }
    when (result) {
        is McpInvocationResult.Success -> println(result.value)
        is McpInvocationResult.InvalidArguments -> println(result.asMcpToolResult())
    }
}
```

Advertise `descriptor` through your host. It contains `name`, `description` and `inputSchema`. The example prints `Hello, Ada!`. With `emptyMap()`, the handler is skipped and `asMcpToolResult()` supplies error fields that your host can serialize.

## Optional structured results

To validate a response too, keep the imports and `tool` above and add an output class. Advertise the new descriptor, which includes `outputSchema`.

```kotlin
data class Greeting(@Option(longName = "message") val message: String)

val checked = tool.withOutputSchema(Greeting::class)
val checkedDescriptor = checked.descriptor()
val reply = checked.invoke(mapOf("name" to "Ada")) {
    mapOf("message" to "Hello, ${it.name}!")
}
```

| Outcome | What the host receives |
| --- | --- |
| Success | `isError = false`, a snapshot of the supplied fields in `structuredContent` and matching JSON in a text block |
| Invalid input | `isError = true` and a text diagnostic. The handler never runs. |
| Invalid output | `isError = true` and a generic `INVALID_OUTPUT` message. The rejected data stays private. |

The output model supports [built-in fields](../docs/PROJECT_MAP.md#input-types), including enums and lists of strings. Omitted optional fields stay omitted. Nested objects and custom converters are unsupported for output. Handler exceptions propagate to your host.

## Custom inputs

Register a converter on the parser **before** creating the tool. The converter accepts a string and enforces the rules it advertises.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.converters.SchemaAwareTypeConverter
import com.joelromanpr.commandline.ktx.mcp.mcpTool

data class Sku(val code: String)
data class Lookup(@Option(longName = "sku") val sku: Sku)

object SkuConverter : SchemaAwareTypeConverter<Sku> {
    private val pattern = Regex("^SKU-[0-9]{4}$")
    override val schema = mapOf("type" to "string", "pattern" to pattern.pattern)

    override fun convert(value: String): Sku {
        require(pattern.matches(value))
        return Sku(value)
    }
}

val parser = Parser(mapOf(Sku::class to SkuConverter))
val lookup = parser.mcpTool<Lookup>("lookup", "Look up a product")
val result = lookup.invoke(mapOf("sku" to "SKU-0042")) { it.sku }
```

The parser copies converter registrations and schemas at construction. Explicit `mcpTool(customTypeSchemas = ...)` entries override converter schemas. Both require `"type": "string"`. Tool creation requires a registered converter even when a schema is supplied.
