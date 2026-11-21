/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// The host key a run is compared under: its factors, its canonical form and its readable name, which names the
/// module's baseline file (design.md, sections 8.1, 12.3 and 12.4). The factors of the OS and the hardware are read
/// by [HostFactors]; one that cannot be read is [#UNKNOWN], and kept in the key.
///
/// @param factors the factors, by name
record HostKey(Map<String, String> factors) {

    /// A factor that could not be read.
    static final String UNKNOWN = "unknown";

    private static final ObjectMapper JSON = new ObjectMapper();

    /// The factors the readable name is made of, in its order.
    private static final List<String> READABLE = List.of("cpu.arch", "cpu.model", "cpu.logical", "memory", "os.name",
        "os.version", "jvm.feature", "jvm.gc");

    /// What the readable name leaves out of a CPU's model: trademark marks and a frequency.
    private static final Pattern MODEL_NOISE = Pattern.compile("\\((?:R|TM|tm)\\)|@\\s*[0-9.]+\\s*[GM]Hz");

    HostKey {
        factors = Collections.unmodifiableSortedMap(new TreeMap<>(factors));
    }

    /// Returns the real key: the host's factors, the runner's JVM, the module's declared options that affect
    /// performance, and the module's own factors (design.md, 8.1).
    ///
    /// @param host the host the OS's and the hardware's factors are read from
    /// @param runner the runner JVM's vendor, feature and collectors, from its declarations
    /// @param cpuSet the CPU set the launches are pinned to, which is keyed (design.md, section 12.4)
    static HostKey real(final HostSource host, final RunnerJvm runner, final List<String> jvmOptions,
                        final Map<String, String> project, final CpuSet cpuSet) {
        Map<String, String> factors = new TreeMap<>(HostFactors.read(host));
        factors.put("cpu.set", cpuSet.factor());
        factors.put("jvm.vendor", runner.vendor());
        factors.put("jvm.feature", runner.feature());
        factors.put("jvm.gc", gc(runner.collectors()));
        factors.put("jvm.options", String.join(" ", performanceOptions(jvmOptions)));
        project.forEach((name, value) -> factors.put("project." + name, value));
        return new HostKey(factors);
    }

    /// Returns the logical cores a factor names, or this JVM's where they are unknown: a reading's quarter is of them.
    static int logicalCores(final String logical) {
        return logical.matches("[1-9]\\d{0,5}") ? Integer.parseInt(logical)
            : Runtime.getRuntime().availableProcessors();
    }

    /// Returns the key's canonical form: each factor as `name=value`, a line each, by name.
    String canonical() {
        return factors.entrySet().stream().map(factor -> factor.getKey() + "=" + factor.getValue() + "\n")
            .collect(Collectors.joining());
    }

    /// Returns the readable name: the readable factors that are known, then the first 8 hex digits of the canonical
    /// form's SHA-256, so that two keys never share a name.
    String readableName() {
        List<String> parts = new ArrayList<>();
        for (final String name : READABLE) {
            String value = factors.getOrDefault(name, UNKNOWN);
            if (!UNKNOWN.equals(value)) {
                parts.add(readable(name, value));
            }
        }
        parts.add(HexFormat.of().formatHex(sha256(canonical())).substring(0, 8));
        return String.join("-", parts).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    }

    /// Returns the options that affect performance, in order: every `-XX:` option, and the heap's sizes.
    static List<String> performanceOptions(final List<String> options) {
        return options.stream().filter(option -> option.startsWith("-XX:") || option.startsWith("-Xms")
            || option.startsWith("-Xmx") || option.startsWith("-Xmn")).toList();
    }

    /// Returns the architecture as the key writes it: `arm64` or `x86-64`.
    static String arch(final String osArch) {
        return switch (osArch) {
            case "aarch64", "arm64" -> "arm64";
            case "amd64", "x86_64" -> "x86-64";
            default -> osArch;
        };
    }

    /// Returns the collector the runner's JVM chose, by its collectors' names.
    static String gc(final List<String> collectors) {
        String names = String.join(" ", collectors);
        Map<String, String> known = new TreeMap<>(Map.of("ZGC", "zgc", "G1", "g1", "Shenandoah", "shenandoah",
            "PS ", "parallel", "Parallel", "parallel", "Copy", "serial", "MarkSweepCompact", "serial",
            "Epsilon", "epsilon"));
        return known.entrySet().stream().filter(entry -> names.contains(entry.getKey())).map(Map.Entry::getValue)
            .findFirst().orElse(UNKNOWN);
    }

    private static String readable(final String name, final String value) {
        return switch (name) {
            case "cpu.model" -> MODEL_NOISE.matcher(value).replaceAll(" ");
            case "cpu.logical" -> value + "c";
            case "memory" -> value + "g";
            case "jvm.feature" -> "jdk" + value;
            default -> value;
        };
    }

    private static byte[] sha256(final String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("every JVM has SHA-256", e);
        }
    }

    /// What the runner reports of its JVM, which the key's JVM factors are.
    ///
    /// @param vendor `java.vendor`
    /// @param version `java.version`, which is recorded, not keyed (R-45)
    /// @param feature the feature release
    /// @param collectors its collectors' names
    record RunnerJvm(String vendor, String version, String feature, List<String> collectors) {

        RunnerJvm {
            collectors = List.copyOf(collectors);
        }

        /// Reads the runner's `runner.json`, which its describe and plan modes write.
        static RunnerJvm read(final Path file, final String prefix) throws RunFailureException {
            try {
                JsonNode runner = JSON.readTree(Files.readString(file));
                List<String> collectors = new ArrayList<>();
                runner.path("garbageCollectors").forEach(collector -> collectors.add(collector.asText()));
                return new RunnerJvm(runner.path("vendor").asText(UNKNOWN), runner.path("version").asText(UNKNOWN),
                    runner.path("feature").asText(UNKNOWN), collectors);
            } catch (final IOException e) {
                throw new RunFailureException(prefix + "the runner did not report its JVM in " + file + ": " + e, e);
            }
        }
    }
}
