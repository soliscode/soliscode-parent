/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// Everything a run's result records (design.md, section 5.2).
///
/// @param id the run's id
/// @param start its start
/// @param end its end
/// @param module the module's name
/// @param path the module's path for `-pl`
/// @param plugin the plugin's version
/// @param full whether it ran every case
/// @param include its include expression, if filtered
/// @param overrides the command line's JMH overrides
/// @param fixtures the fixtures it read
/// @param tree the working copy's state
/// @param host the host key
/// @param recorded what is recorded beside the key, not keyed
/// @param machine the machine's state
/// @param jmh JMH's version
/// @param baselineFile the baseline file for the host key, whether or not it exists
/// @param comparison the comparison's result
/// @param outcome the outcome
record RunSummary(String id, Instant start, Instant end, String module, String path, String plugin, boolean full,
                  Optional<String> include, Map<String, String> overrides, List<String> fixtures, TreeState tree,
                  HostKey host, Map<String, String> recorded, MachineState machine, String jmh, Path baselineFile,
                  Comparison.Result comparison, Outcome outcome) {

    RunSummary {
        overrides = Map.copyOf(overrides);
        fixtures = List.copyOf(fixtures);
        recorded = Map.copyOf(recorded);
    }
}
