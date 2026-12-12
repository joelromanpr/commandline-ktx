/*
 * Copyright (C) 2025 joelromanpr (Joel Roman)
 *
 * Licensed under the MIT License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://opensource.org/licenses/MIT
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.joelromanpr.commandline.ktx.benchmarks;

import com.joelromanpr.commandline.ktx.CommandSpec;
import com.joelromanpr.commandline.ktx.Parser;
import com.joelromanpr.commandline.ktx.core.ParserResult;
import kotlin.jvm.JvmClassMappingKt;
import kotlin.reflect.KClass;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class ParserBenchmark {
    private final KClass<ImportOptions> type = JvmClassMappingKt.getKotlinClass(ImportOptions.class);
    private final Parser parser = new Parser();
    private final CommandSpec<ImportOptions> spec = parser.describe(type);
    private final String[] argv = {"readings.csv", "-b", "50", "--tags=a,b", "--verbose"};
    private final Map<String, Object> fields = Map.of(
        "source", "readings.csv", "batch-size", 50, "tags", List.of("a", "b"), "verbose", true
    );

    @Setup
    public void verifyInputs() {
        ImportOptions expected = new ImportOptions("readings.csv", 50, List.of("a", "b"), true);
        if (!expected.equals(parseCli().getOrThrow()) || !expected.equals(parseStructured().getOrThrow())) {
            throw new IllegalStateException("Benchmark inputs must produce identical import options");
        }
    }

    @Benchmark
    public CommandSpec<ImportOptions> compileDefinition() {
        return CommandSpec.Companion.from(type, Set.of());
    }

    @Benchmark
    public CommandSpec<ImportOptions> cachedDefinition() {
        return parser.describe(type);
    }

    @Benchmark
    public ParserResult<ImportOptions> parseCli() {
        return parser.parseArguments(type, argv);
    }

    @Benchmark
    public ParserResult<ImportOptions> parseStructured() {
        return parser.parseStructured(type, fields);
    }

    @Benchmark
    public Map<String, Object> exportSchema() {
        return spec.toJsonSchema(Map.of());
    }
}
