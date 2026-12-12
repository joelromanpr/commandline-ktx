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
package com.joelromanpr.commandline.ktx.benchmarks

import com.joelromanpr.commandline.ktx.annotations.Option
import com.joelromanpr.commandline.ktx.annotations.Range
import com.joelromanpr.commandline.ktx.annotations.Value

data class ImportOptions(
    @Value(index = 0, required = true) var source: String = "",
    @Option(shortName = 'b', longName = "batch-size", default = "100")
    @Range(min = 1, max = 1000) var batchSize: Int = 0,
    @Option(longName = "tags", separator = ",") var tags: List<String> = emptyList(),
    @Option(longName = "verbose") var verbose: Boolean = false
)
