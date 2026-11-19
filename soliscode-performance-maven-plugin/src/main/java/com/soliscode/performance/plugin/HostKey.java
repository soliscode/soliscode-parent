package com.soliscode.performance.plugin;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/// The host key a run is compared under: its factors, its canonical form and its readable name, which names the
/// module's baseline file (design.md, sections 8.1 and 12.3). Until #27 reads the others by command, the real factors
/// are those Java gives; the rest are [#UNKNOWN], and kept in the key.
///
/// @param factors the factors, by name
record HostKey(Map<String, String> factors) {

    /// A factor that could not be read.
    static final String UNKNOWN = "unknown";

    /// The factors the readable name is made of, in its order.
    private static final List<String> READABLE = List.of("cpu.arch", "cpu.model", "cpu.logical", "memory", "os.name",
        "os.version", "jvm.feature", "jvm.gc");

    private static final long GIB = 1L << 30;

    HostKey {
        factors = Collections.unmodifiableSortedMap(new TreeMap<>(factors));
    }

    /// Returns the real key: what this JVM and the runner's report give, the module's declared options that affect
    /// performance, and the module's own factors (design.md, 12.3).
    ///
    /// @param runner the runner JVM's vendor, feature and collectors, from its declarations
    static HostKey real(final RunnerJvm runner, final List<String> jvmOptions, final Map<String, String> project) {
        Map<String, String> factors = new TreeMap<>();
        factors.put("cpu.arch", arch(System.getProperty("os.arch", UNKNOWN)));
        factors.put("cpu.model", UNKNOWN);
        factors.put("cpu.logical", String.valueOf(Runtime.getRuntime().availableProcessors()));
        factors.put("cpu.physical", UNKNOWN);
        factors.put("memory", memory());
        factors.put("os.name", System.getProperty("os.name", UNKNOWN).toLowerCase(Locale.ROOT));
        factors.put("os.version", UNKNOWN);
        factors.put("jvm.vendor", runner.vendor());
        factors.put("jvm.feature", runner.feature());
        factors.put("jvm.gc", gc(runner.collectors()));
        factors.put("jvm.options", String.join(" ", performanceOptions(jvmOptions)));
        project.forEach((name, value) -> factors.put("project." + name, value));
        return new HostKey(factors);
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
            case "cpu.logical" -> value + "c";
            case "memory" -> value + "g";
            case "jvm.feature" -> "jdk" + value;
            default -> value;
        };
    }

    private static String memory() {
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            return String.valueOf(Math.round((double) os.getTotalMemorySize() / GIB));
        }
        return UNKNOWN;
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
    /// @param feature the feature release
    /// @param collectors its collectors' names
    record RunnerJvm(String vendor, String feature, List<String> collectors) {

        RunnerJvm {
            collectors = List.copyOf(collectors);
        }
    }
}
