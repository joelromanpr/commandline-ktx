# commandline-ktx

[![Build](https://img.shields.io/github/actions/workflow/status/joelromanpr/commandline-ktx/verify.yml?branch=main)](https://github.com/joelromanpr/commandline-ktx/actions/workflows/verify.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.joelromanpr/commandline-ktx.svg)](https://central.sonatype.com/artifact/io.github.joelromanpr/commandline-ktx)
[![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-30363D?logo=githubsponsors&logoColor=EA4AAA)](https://github.com/sponsors/joelromanpr)

**One Kotlin data class for your CLI and your agent tools.** Parse arguments, validate typed maps and generate JSON Schema on JVM 17. Your application decides what to run and how to handle errors.

[Try the demo](#try-the-demo) · [Install](#install) · [Onboard your agent](#onboard-your-agent) · [Parser reference](docs/PROJECT_MAP.md)

## Try the demo

With JDK 17 installed, run this from the repository root.

```sh
./gradlew -q :demo:run --args='--name Ada'
```

```text
Hello, Ada!
```

Try `--name Ada --count 2 --case UPPER` or `--help`. The [demo guide](demo/README.md) shows how to send the same request as JSON.

## Install

Add Maven Central and the core dependency to your Kotlin/JVM project.

```kotlin
repositories { mavenCentral() }

dependencies {
    implementation("io.github.joelromanpr:commandline-ktx:2.2.0")
}
```

<details>
<summary>Maven</summary>

```xml
<dependency>
    <groupId>io.github.joelromanpr</groupId>
    <artifactId>commandline-ktx</artifactId>
    <version>2.2.0</version>
</dependency>
```

</details>

## Write your first command

Save this as `Main.kt`. The name is required. The count defaults to one and accepts values from one to five.

```kotlin
import com.joelromanpr.commandline.ktx.Parser
import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.core.ParserResult

data class Greet(
    @Option(longName = "name") val name: String,
    @Option(longName = "count", default = "1") @Range(min = 1, max = 5) val count: Int
)

fun main(args: Array<String>) {
    when (val result = Parser.Default.parseArguments<Greet>(args)) {
        is ParserResult.Parsed -> repeat(result.value.count) { println("Hello, ${result.value.name}!") }
        is ParserResult.NotParsed -> result.errors.forEach { System.err.println(it.message) }
    }
}
```

Run `Main.kt` with `--name Ada --count 2` for two greetings. Change the count to `0` to see a validation error.

For a job or agent, reuse `Greet` with a typed map. The same limits apply. Structured calls ignore environment variables and config files.

```kotlin
val schema = Parser.Default.describe<Greet>().toJsonSchema()
val result = Parser.Default.parseStructured<Greet>(mapOf("name" to "Ada", "count" to 2))
```

## Onboard your agent

Open this repository in your coding agent and paste this prompt.

```text
Read skills/commandline-ktx/SKILL.md. Inspect the greet tool and make
one call for Ada with count 2 in uppercase. Then try count 0. Show the valid
result, how you detected the error, and the equivalent CLI command.
```

**Working in another project?** Attach the [standalone skill](skills/commandline-ktx/SKILL.md) to your agent and adapt this request.

```text
Use commandline-ktx to give our import job a CLI and a typed tool input.
Require one filename and a batch size from 1 to 100. Reuse our handler
and test that invalid inputs never start an import.
```

## Guides

| I want to… | Start here |
| --- | --- |
| Use positional values, enums, groups or config files | [Parser reference](docs/PROJECT_MAP.md) |
| Connect a tool to an existing MCP host | [MCP bridge](mcp-bridge/README.md) |
| Add subcommands and Bash, Zsh or Fish completion | [Commands and completion](docs/COMMANDS.md) |
| Compare performance or public JVM signatures | [Benchmarks and compatibility](benchmarks/README.md) |
| Upgrade an existing project | [2.2.0](docs/releases/v2.2.0.md) · [2.1.0](docs/releases/v2.1.0.md) · [1.x migration](docs/releases/v2.0.0.md) |

[Contributing](CONTRIBUTING.md) · [MIT license](LICENSE)

## Sponsorship

Your support helps me keep validation consistent across CLI flags, structured inputs, and the MCP bridge, with runnable examples for each.

**[Sponsor monthly](https://github.com/sponsors/joelromanpr)** · [Give once](https://github.com/sponsors/joelromanpr?frequency=one-time)
