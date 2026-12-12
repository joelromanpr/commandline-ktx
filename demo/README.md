# One greeting, two ways to call it

The CLI and the local agent tool share [`Greet`](src/main/kotlin/commandline/ktx/demo/Demo.kt). Both use the same defaults, validate the same fields and call `messages()`. The example runs locally with JDK 17. You can try it without an AI account or an MCP server.

## 1. Try the CLI

Run these from the repository root.

```sh
./gradlew -q :demo:run --args='--help'
./gradlew -q :demo:run --args='--name Ada --count 2 --case UPPER'
```

```text
HELLO, ADA!
HELLO, ADA!
```

Change `--text` to change the opening word. Try `--name "Ada Lovelace"` for a name with spaces. The CLI writes errors to stderr and exits with status 2 for invalid arguments.

## 2. Onboard your agent

Give a coding agent the [prompt in the README](../README.md#onboard-your-agent) or follow these steps yourself. Build the local launcher once so each call prints just the tool response.

```sh
./gradlew -q :demo:installDist
demo/build/install/demo/bin/demo agent describe
```

The descriptor names the tool `greet`. Its `inputSchema` requires `name`, limits `count` to 1–5 and lists the allowed values for `case`. Its `outputSchema` requires a list of strings called `messages`.

Send one JSON object on stdin. Use plain field names and a numeric count.

```sh
printf '%s\n' '{"name":"Ada","count":2,"case":"UPPER"}' | demo/build/install/demo/bin/demo agent call
```

Read `isError` first. When it is `false`, the `structuredContent` field contains the result.

```json
{"messages":["HELLO, ADA!","HELLO, ADA!"]}
```

## 3. Try a rejected call

```sh
printf '%s\n' '{"name":"Ada","count":0}' | demo/build/install/demo/bin/demo agent call
```

A completed tool call can still have `isError: true`. For this request, decode the JSON in `content[0].text` to find the `VALIDATION_FAILED` diagnostic on `count`. The handler never runs and the response omits `structuredContent`.

[Agent.kt](src/main/kotlin/commandline/ktx/demo/Agent.kt) handles JSON and invokes the [MCP bridge](../mcp-bridge/README.md). The launcher processes one request and exits. For another example, try the [nested text commands and shell completion](../docs/COMMANDS.md).
