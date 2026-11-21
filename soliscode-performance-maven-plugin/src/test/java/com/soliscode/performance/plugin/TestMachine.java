/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.soliscode.performance.runner.RunnerFiles;

/// Machines for the plugin's tests: a quiet one, whose load is low and which runs on mains power, its factors those of
/// this JVM's cores; and stand-in launchers that answer the runner's plan mode.
final class TestMachine {

    /// The logical cores the quiet machine has.
    static final int CORES = Runtime.getRuntime().availableProcessors();

    private TestMachine() {
    }

    /// A quiet machine: load 0, on mains, not in low-power mode, nothing keeping it awake, its wait's clock
    /// simulated.
    static Machine quiet() {
        return machine(0.0, "'AC Power'");
    }

    /// A machine with the given load average and the given `pmset -g batt` source, `'AC Power'` or `'Battery Power'`.
    static Machine machine(final double loadAverage, final String source) {
        return new Machine(host(source), () -> loadAverage, Machine.Clocks.REAL, Machine.Awake.NONE,
            Machine.WaitClock.simulated());
    }

    /// A macOS host whose factors are known, its power the given source.
    static HostSource host(final String source) {
        return new Stub("macos", Map.of(
            "sysctl -n machdep.cpu.brand_string", "Test CPU\n",
            "sysctl -n hw.logicalcpu", CORES + "\n",
            "sysctl -n hw.physicalcpu", CORES + "\n",
            "sysctl -n hw.memsize", "17179869184\n",
            "sysctl -n kern.hv_vmm_present", "0\n",
            "sw_vers -productVersion", "27.1\n",
            "pmset -g batt", "Now drawing from " + source + "\n",
            "pmset -g", " powermode            0\n",
            "pmset -g therm", "Note: No thermal warning level has been recorded\n"), Map.of());
    }

    /// Wraps a stand-in runner so that it answers the plan mode with an empty plan, as the runner does for a module
    /// with nothing to estimate, and runs every other launch.
    static Launcher planned(final Launcher launcher) {
        return (command, log) -> {
            if (command.size() > 1 && "plan".equals(command.get(command.size() - 2))) {
                Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.PLAN), "{\"estimates\":[]}");
                // the runner's JVM, which the plan mode reports as the real one does, for the run's key
                Files.writeString(Path.of(command.getLast()).resolve(RunnerFiles.RUNNER),
                    "{\"vendor\":\"v\",\"version\":\"25.0.1\",\"feature\":25,\"garbageCollectors\":[]}");
                return RunnerFiles.EXIT_MEASURED;
            }
            return launcher.run(command, log);
        };
    }

    /// A host of fixed outputs: each command by its line, each file by its path.
    ///
    /// @param os the OS
    /// @param commands each command's output, which exited 0
    /// @param files each file's contents
    record Stub(String os, Map<String, String> commands, Map<String, String> files) implements HostSource {

        @Override
        public String arch() {
            return "aarch64";
        }

        @Override
        public Optional<Output> command(final String... command) {
            return Optional.ofNullable(commands.get(String.join(" ", command))).map(text -> Output.of(0, text));
        }

        @Override
        public Optional<String> file(final String path) {
            return Optional.ofNullable(files.get(path));
        }

        @Override
        public List<String> directory(final String path) {
            return List.of();
        }
    }
}
