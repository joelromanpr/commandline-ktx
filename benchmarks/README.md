# Parser benchmarks and API checks

The unpublished `benchmarks` module runs [OpenJDK JMH](https://github.com/openjdk/jmh) with the Java 17 toolchain. JMH and its annotation processor stay in this module. The regular build compiles the benchmarks and checks the published APIs. Performance runs are opt-in.

## Run the benchmarks

From the repository root, use this short run to verify that all five cases start and finish in separate JVMs.

```bash
./gradlew :benchmarks:run --args='-wi 1 -i 1 -w 100ms -r 100ms -f 1 -foe true'
```

For a comparison, run the default three warmup iterations and five measurement iterations of one second each, with two JVM forks per case.

```bash
./gradlew :benchmarks:run --args='-foe true -rf json -rff build/results.json'
```

Results go to `benchmarks/build/results.json`. Compare the same command on an idle machine with the same JDK, hardware and JVM settings. Save each revision's output separately. Use the reported error bounds when interpreting timing differences. The short run only checks the harness.

| Case | Work measured per operation |
| --- | --- |
| `compileDefinition` | Inspect the Kotlin input class and compile a fresh `CommandSpec` in a warmed JVM. |
| `cachedDefinition` | Retrieve the already compiled definition from a reused parser. |
| `parseCli` | Parse a positional file, ranged integer, delimited list and Boolean flag. |
| `parseStructured` | Parse the equivalent typed fields from a prebuilt map. |
| `exportSchema` | Build the JSON-compatible schema map from a compiled definition. |

JMH consumes each return value. The setup checks that both parsing paths produce the expected object before collecting timings. Input creation and JSON encoding are outside the measurement.

## Review API changes

The Kotlin Gradle plugin compares the public JVM signatures of both published modules with [the core baseline](../library/api/library.api) and [the bridge baseline](../mcp-bridge/api/mcp-bridge.api). Run the checks directly or use `./gradlew spotlessCheck build` for full verification.

```bash
./gradlew :library:checkLegacyAbi :mcp-bridge:checkLegacyAbi
```

The check reports additions as well as removals. Review each difference for compatibility before changing the baseline. For intentional changes, regenerate the affected files, review the diff and commit it alongside the implementation.

```bash
./gradlew :library:updateLegacyAbi :mcp-bridge:updateLegacyAbi
git diff -- library/api/library.api mcp-bridge/api/mcp-bridge.api
./gradlew spotlessCheck build
```

The signature check cannot establish source or behavioral compatibility. Keep consumer tests for behavior, default arguments and inline APIs, and call out any breaking changes in the pull request.
