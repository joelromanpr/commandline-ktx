# MCP bridge

`commandline-ktx-mcp-bridge` turns one annotated command into JSON-compatible MCP tool descriptor fields and validates tool arguments through the same parser used for command-line input. It adds no MCP server, transport, or SDK dependency.

An existing JVM-based MCP host could use it to expose a data import, laboratory test, or ground-side telemetry query. These are example integrations; this module supplies input metadata and validation, while the host supplies the operation and its permissions.

Integration sketch (`countItems`, `sendResult`, and `sendToolError` are application functions):

```kotlin
class CountInput {
    @Option(longName = "count", required = true)
    var count: Int = 0
}

val tool = Parser.Default.mcpTool<CountInput>(
    name = "count_items",
    description = "Count the requested items"
)
val descriptor = tool.descriptor() // name, description, inputSchema

val result = tool.invoke(mapOf("count" to 3)) { input ->
    countItems(input.count)
}
when (result) {
    is McpInvocationResult.Success -> sendResult(result.value)
    is McpInvocationResult.InvalidArguments -> sendToolError(result.asMcpToolResult())
}
```

Your MCP host serializes the descriptor and result fields using its own SDK. It also owns authorization, rate limits, confirmation for side effects, and output serialization. Invalid arguments return stable error codes and field names without echoing supplied values. Supply a string schema through the converter or `mcpTool(customTypeSchemas = ...)`.

Register the converter on the parser before creating a tool. The parser copies the registration map at construction. Tool creation rejects a missing converter for any custom option or positional input, even when a schema is supplied. Standalone schema export remains available without a converter. Recompile callers of the inline `mcpTool` function to pick up the registration check.

## Custom inputs

`SchemaAwareTypeConverter` lets a converter supply its own schema. This example uses the same SKU pattern in the tool descriptor and the validation code.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.converters.SchemaAwareTypeConverter
import com.joelromanpr.commandline.ktx.mcp.mcpTool

data class Sku(val code: String)

object SkuConverter : SchemaAwareTypeConverter<Sku> {
    private val pattern = Regex("^SKU-[0-9]{4}$")
    override val schema = mapOf("type" to "string", "pattern" to pattern.pattern)

    override fun convert(value: String): Sku {
        require(pattern.matches(value))
        return Sku(value)
    }
}

class Lookup {
    @Option(longName = "sku", required = true) var sku: Sku? = null
}

val parser = Parser(mapOf(Sku::class to SkuConverter))
val lookup = parser.mcpTool<Lookup>("lookup", "Look up a product")
val result = lookup.invoke(mapOf("sku" to "SKU-0042")) { it.sku }
```

The parser snapshots the schema when constructed. Explicit `customTypeSchemas` entries override converter schemas. Both paths require `"type": "string"`. The converter must enforce any advertised pattern or format. The host supplies decoded numbers for numeric inputs and exact constant names for native enums.

## Optional structured results

Use `withOutputSchema` when the host wants to advertise a result shape and check each response. This example counts nonblank lines in a list.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.mcp.mcpTool
import com.joelromanpr.commandline.ktx.mcp.withOutputSchema

class Lines {
    @Option(longName = "lines", required = true)
    var lines: List<String> = emptyList()
}

class LineCount {
    @Option(longName = "count", required = true)
    @Range(min = 0)
    var count: Int = 0
}

fun main() {
    val tool = Parser.Default.mcpTool<Lines>("count_lines", "Count nonblank lines")
        .withOutputSchema(LineCount::class)
    val descriptor = tool.descriptor()
    check("outputSchema" in descriptor)

    val result = tool.invoke(mapOf("lines" to listOf("first", " ", "last"))) { input ->
        mapOf("count" to input.lines.count { it.isNotBlank() })
    }
    check(result["structuredContent"] == mapOf("count" to 2))
}
```

The wrapper returns [MCP tool result fields](https://modelcontextprotocol.io/specification/2026-07-28/server/tools#structured-content) ready for the host to serialize. A successful call includes a snapshot of the supplied fields in `structuredContent` and matching JSON in a text block. Only include fields that the client should receive. Omitted optional fields stay omitted.

The output model uses the built-in parser types, including exact enum names and string lists. Supply JSON-compatible values with canonical field names. Use `Long` or `BigDecimal` for large integers to avoid floating-point rounding. Custom output converters and arbitrary nested objects are unsupported.

Invalid input skips the handler. Invalid output returns a generic `INVALID_OUTPUT` message without disclosing handler data. Both errors use `isError = true` and omit `structuredContent`. Handler exceptions propagate to the host.
