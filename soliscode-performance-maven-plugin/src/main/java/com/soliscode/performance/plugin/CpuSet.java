/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Pattern;

/// The module's `cpuSet`, the CPUs its launches are pinned to on Linux with `taskset -c` (R-54, design.md, sections
/// 8.2 and 12.4): checked with the module's configuration, before anything is launched; applied where `taskset` is on
/// the path and accepts the set; and keyed, as `cpu.set`, so that a run meets only a baseline pinned as it is.
///
/// @param configured the set as configured, empty if none is
/// @param applied whether the launches are pinned to it
/// @param why why it is not applied, where one is configured and not
record CpuSet(Optional<String> configured, boolean applied, Optional<String> why) {

    /// The key's factor for a run pinned to no set.
    static final String NONE = "none";

    /// No set configured.
    static final CpuSet UNPINNED = new CpuSet(Optional.empty(), false, Optional.empty());

    private static final Pattern RANGE = Pattern.compile("\\d{1,4}(-\\d{1,4})?");

    private static final Pattern COMMA = Pattern.compile(",");

    private static final Pattern DASH = Pattern.compile("-");

    /// Checks the configured set and probes whether this host can apply it.
    ///
    /// @throws GateException if it is not a CPU list, or `taskset` refuses it
    static CpuSet of(final Optional<String> configured, final HostSource host) throws GateException {
        if (configured.isEmpty()) {
            return UNPINNED;
        }
        String set = configured.get().strip();
        if (!isList(set)) {
            throw new GateException("the cpuSet " + set + " is not a CPU list as taskset -c takes it, such as 2-5 or "
                + "0,2,4-7");
        }
        if (!"linux".equals(host.os())) {
            return new CpuSet(Optional.of(set), false, Optional.of(host.os() + " cannot pin a process to CPUs"));
        }
        Optional<HostSource.Output> probe = host.command("taskset", "-c", set, "grep", "Cpus_allowed_list",
            "/proc/self/status");
        if (probe.isEmpty()) {
            return new CpuSet(Optional.of(set), false, Optional.of("taskset is not on the path"));
        }
        if (probe.get().exit() != 0) {
            throw new GateException("the cpuSet " + set + " cannot be applied: taskset -c " + set + " exited "
                + probe.get().exit() + " (" + probe.get().errors().strip() + "): a CPU the machine does not have, a "
                + "range from high to low, or a taskset that timed out");
        }
        String allowed = probe.get().text().replaceFirst("(?s)^\\s*Cpus_allowed_list:\\s*", "").strip();
        if (!isList(allowed) || !cpus(allowed).equals(cpus(set))) {
            throw new GateException("the cpuSet " + set + " cannot be applied whole: a process pinned to it may run on "
                + allowed + " alone (a cgroup allows only those), so the key would name CPUs the run did not have");
        }
        return new CpuSet(Optional.of(set), true, Optional.empty());
    }

    /// Whether the text is a CPU list: single CPUs and ranges, separated by commas.
    private static boolean isList(final String text) {
        return Arrays.stream(COMMA.split(text, -1)).allMatch(range -> RANGE.matcher(range).matches());
    }

    /// Expands a CPU list to its CPUs.
    static SortedSet<Integer> cpus(final String list) {
        SortedSet<Integer> cpus = new TreeSet<>();
        for (final String range : COMMA.split(list, -1)) {
            String[] ends = DASH.split(range, 2);
            int first = Integer.parseInt(ends[0]);
            int last = ends.length == 2 ? Integer.parseInt(ends[1]) : first;
            for (int cpu = first; cpu <= last; cpu++) {
                cpus.add(cpu);
            }
        }
        return cpus;
    }

    /// The key's factor: the set applied, or [#NONE].
    String factor() {
        return applied ? configured.orElseThrow() : NONE;
    }

    /// What a launch's command is run under: `taskset -c <set>` where it is applied, or nothing.
    List<String> prefix() {
        return applied ? List.of("taskset", "-c", configured.orElseThrow()) : List.of();
    }

    /// What the result records.
    String recorded() {
        if (configured.isEmpty()) {
            return NONE;
        }
        return configured.get() + (applied ? " (applied)" : " (not applied: " + why.orElse("") + ")");
    }
}
