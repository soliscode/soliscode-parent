/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Reads the host key's factors of the OS and the hardware, and the values recorded beside the key, on macOS and on
/// Linux, each from its source in design.md's section 8.1 through a [HostSource]; a factor that cannot be read is
/// [HostKey#UNKNOWN], and kept (R-40a, section 12.4).
final class HostFactors {

    private static final long KIB_PER_GIB = 1L << 20;

    private static final double BYTES_PER_GIB = 1L << 30;

    private static final Pattern LINES = Pattern.compile("\n");

    private static final Pattern BLOCKS = Pattern.compile("\n\\s*\n");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Pattern DOT = Pattern.compile("\\.");

    private static final Pattern KERNEL = Pattern.compile("^(\\d+\\.\\d+)");

    private HostFactors() {
    }

    /// Returns the factors read by command and file: `cpu.arch`, `cpu.model`, `cpu.logical`, `cpu.physical`,
    /// `memory`, `os.name` and `os.version`.
    static Map<String, String> read(final HostSource host) {
        Map<String, String> factors = new TreeMap<>();
        factors.put("cpu.arch", HostKey.arch(host.arch()));
        switch (host.os()) {
            case "macos" -> macos(host, factors);
            case "linux" -> linux(host, factors);
            default -> {
                factors.put("cpu.model", HostKey.UNKNOWN);
                factors.put("cpu.logical", HostKey.UNKNOWN);
                factors.put("cpu.physical", HostKey.UNKNOWN);
                factors.put("memory", HostKey.UNKNOWN);
                factors.put("os.name", host.os());
                factors.put("os.version", HostKey.UNKNOWN);
            }
        }
        return factors;
    }

    /// Returns the values recorded beside the key, not keyed: the container or VM and the CPU limit it sees (R-44).
    static Map<String, String> recorded(final HostSource host) {
        Map<String, String> recorded = new LinkedHashMap<>();
        switch (host.os()) {
            case "macos" -> {
                recorded.put("container", host.succeeded("sysctl", "-n", "kern.hv_vmm_present").map(String::strip)
                    .map(present -> "1".equals(present) ? "vm" : "none").orElse(HostKey.UNKNOWN));
                recorded.put("cpu.limit", "none");
            }
            case "linux" -> {
                recorded.put("container", host.command("systemd-detect-virt").map(output -> output.text().strip())
                    .filter(text -> !text.isEmpty()).orElse(HostKey.UNKNOWN));
                recorded.put("cpu.limit", cgroupLimit(host));
            }
            default -> {
                recorded.put("container", HostKey.UNKNOWN);
                recorded.put("cpu.limit", HostKey.UNKNOWN);
            }
        }
        return recorded;
    }

    private static void macos(final HostSource host, final Map<String, String> factors) {
        factors.put("cpu.model", sysctl(host, "machdep.cpu.brand_string").map(HostFactors::words)
            .orElse(HostKey.UNKNOWN));
        factors.put("cpu.logical", sysctl(host, "hw.logicalcpu").flatMap(HostFactors::whole).orElse(HostKey.UNKNOWN));
        factors.put("cpu.physical", sysctl(host, "hw.physicalcpu").flatMap(HostFactors::whole)
            .orElse(HostKey.UNKNOWN));
        factors.put("memory", sysctl(host, "hw.memsize").flatMap(HostFactors::number)
            .map(bytes -> String.valueOf(Math.round(bytes / BYTES_PER_GIB))).orElse(HostKey.UNKNOWN));
        factors.put("os.name", "macos");
        factors.put("os.version", host.succeeded("sw_vers", "-productVersion").map(String::strip)
            .filter(version -> version.matches("\\d+(\\.\\d+)*")).map(version -> DOT.split(version, 2)[0])
            .orElse(HostKey.UNKNOWN));
    }

    private static void linux(final HostSource host, final Map<String, String> factors) {
        Optional<String> cpuinfo = host.file("/proc/cpuinfo");
        factors.put("cpu.model", cpuinfo.flatMap(text -> field(text, "model name"))
            .or(() -> host.succeeded("lscpu").flatMap(text -> field(text, "Model name"))).map(HostFactors::words)
            .orElse(HostKey.UNKNOWN));
        factors.put("cpu.logical", host.succeeded("nproc", "--all").flatMap(HostFactors::whole)
            .orElse(HostKey.UNKNOWN));
        factors.put("cpu.physical", cpuinfo.flatMap(HostFactors::cores)
            .or(() -> host.succeeded("lscpu", "-p=core,socket").flatMap(HostFactors::parsableCores))
            .orElse(HostKey.UNKNOWN));
        factors.put("memory", host.file("/proc/meminfo").flatMap(text -> field(text, "MemTotal"))
            .map(total -> total.replaceFirst("\\s*kB$", "")).flatMap(HostFactors::number)
            .map(kib -> String.valueOf(Math.round(kib / KIB_PER_GIB))).orElse(HostKey.UNKNOWN));
        Optional<String> release = host.file("/etc/os-release");
        factors.put("os.name", release.flatMap(text -> variable(text, "ID")).orElse(HostKey.UNKNOWN));
        Optional<String> version = release.flatMap(text -> variable(text, "VERSION_ID"));
        Optional<String> kernel = host.succeeded("uname", "-r").map(String::strip).map(KERNEL::matcher)
            .filter(Matcher::find).map(matcher -> matcher.group(1));
        factors.put("os.version", version.isPresent() && kernel.isPresent() ? version.get() + "-" + kernel.get()
            : HostKey.UNKNOWN);
    }

    private static Optional<String> sysctl(final HostSource host, final String name) {
        return host.succeeded("sysctl", "-n", name).map(String::strip).filter(value -> !value.isEmpty());
    }

    /// A `name : value` field of `/proc/cpuinfo`, `/proc/meminfo` or `lscpu`: its first.
    static Optional<String> field(final String text, final String name) {
        for (final String line : LINES.split(text, -1)) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).strip().equals(name)) {
                String value = line.substring(colon + 1).strip();
                return value.isEmpty() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }

    /// A `NAME=value` variable of `/etc/os-release`, its quotes removed.
    static Optional<String> variable(final String text, final String name) {
        for (final String line : LINES.split(text, -1)) {
            if (line.startsWith(name + "=")) {
                String value = line.substring(name.length() + 1).strip().replaceAll("^[\"']|[\"']$", "");
                return value.isEmpty() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }

    /// The physical cores of `/proc/cpuinfo`: its distinct (`physical id`, `core id`) pairs; empty where it has none.
    static Optional<String> cores(final String cpuinfo) {
        Set<String> pairs = new HashSet<>();
        for (final String block : BLOCKS.split(cpuinfo, -1)) {
            Optional<String> socket = field(block, "physical id");
            Optional<String> core = field(block, "core id");
            if (socket.isPresent() && core.isPresent()) {
                pairs.add(socket.get() + "/" + core.get());
            }
        }
        return pairs.isEmpty() ? Optional.empty() : Optional.of(String.valueOf(pairs.size()));
    }

    /// The physical cores of `lscpu -p=core,socket`: its distinct lines but comments.
    static Optional<String> parsableCores(final String text) {
        Set<String> pairs = new HashSet<>();
        for (final String line : LINES.split(text, -1)) {
            String pair = line.strip();
            if (!pair.isEmpty() && !pair.startsWith("#")) {
                pairs.add(pair);
            }
        }
        return pairs.isEmpty() ? Optional.empty() : Optional.of(String.valueOf(pairs.size()));
    }

    /// The CPU limit Maven's own cgroup sees: the lowest `cpu.max` of its cgroup (`/proc/self/cgroup`'s `0::` line)
    /// and each above it, since a quota is inherited; `none` where none limits it; `unknown` where none could be
    /// read (cgroups v1).
    static String cgroupLimit(final HostSource host) {
        String group = host.file("/proc/self/cgroup").flatMap(text -> LINES.splitAsStream(text)
            .filter(line -> line.startsWith("0::")).findFirst()).map(line -> line.substring(3).strip()).orElse("/");
        Optional<Double> lowest = Optional.empty();
        boolean read = false;
        for (String path = group; ; path = path.substring(0, path.lastIndexOf('/'))) {
            Optional<String> limit = host.file("/sys/fs/cgroup" + (path.equals("/") ? "" : path) + "/cpu.max")
                .map(HostFactors::cpuLimit);
            read |= limit.filter(value -> !HostKey.UNKNOWN.equals(value)).isPresent();
            Optional<Double> cores = limit.filter(value -> value.matches("[0-9.]+")).map(Double::parseDouble);
            if (cores.isPresent() && lowest.map(value -> cores.get() < value).orElse(true)) {
                lowest = cores;
            }
            if (path.lastIndexOf('/') <= 0) {
                break;
            }
        }
        if (lowest.isPresent()) {
            return BigDecimal.valueOf(lowest.get()).stripTrailingZeros().toPlainString();
        }
        return read ? "none" : HostKey.UNKNOWN;
    }

    /// The cgroup's `cpu.max`, `<quota> <period>` or `max <period>`, as cores.
    static String cpuLimit(final String cpuMax) {
        String[] parts = WHITESPACE.split(cpuMax.strip(), -1);
        if (parts.length == 2 && "max".equals(parts[0])) {
            return "none";
        }
        if (parts.length == 2 && parts[0].matches("\\d+") && parts[1].matches("[1-9]\\d*")) {
            return BigDecimal.valueOf(Double.parseDouble(parts[0]) / Double.parseDouble(parts[1]))
                .setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        return HostKey.UNKNOWN;
    }

    private static String words(final String model) {
        return model.strip().replaceAll("\\s+", " ");
    }

    private static Optional<String> whole(final String text) {
        String value = text.strip();
        return value.matches("[1-9]\\d*") ? Optional.of(value) : Optional.empty();
    }

    private static Optional<Double> number(final String text) {
        String value = text.strip();
        return value.matches("\\d+") ? Optional.of(Double.parseDouble(value)) : Optional.empty();
    }
}
