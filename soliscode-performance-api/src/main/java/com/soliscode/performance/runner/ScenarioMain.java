/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import com.soliscode.performance.PerformanceScenario;
import com.soliscode.performance.ScenarioBound;
import com.soliscode.performance.ScenarioContext;
import com.soliscode.performance.ScenarioFactor;
import com.soliscode.performance.ScenarioMetric;
import com.soliscode.performance.ScenarioResult;

/// The entry point of a scenario JVM: runs one point of one scenario once and writes its [ScenarioResult] as JSON.
/// Its arguments are the scenario's class, the point's properties file, the result file, the scratch directory
/// and the run's request, whose declared JVM options the scenario's context holds (not this JVM's own arguments,
/// which its environment may add to).
/// On failure it writes the error beside the result file, with the suffix `.error`, and exits 1.
public final class ScenarioMain {

    private static final String ERROR_SUFFIX = ".error";

    private ScenarioMain() {
    }

    /// Runs the point and exits with its status.
    ///
    /// @param args the scenario's class, the point file, the result file, the scratch directory and the request
    public static void main(final String[] args) {
        System.exit(run(args));
    }

    static int run(final String[] args) {
        if (args.length != 5) {
            return 2;
        }
        Path result = Path.of(args[2]);
        try {
            PerformanceScenario scenario = Class.forName(args[0], true, ScenarioMain.class.getClassLoader())
                .asSubclass(PerformanceScenario.class).getConstructor().newInstance();
            ScenarioContext context = new ScenarioContext(RunRequest.load(Path.of(args[4])).jvmOptions(),
                Path.of(args[3]));
            Files.writeString(result, Json.write(json(scenario.run(context, point(Path.of(args[1]))))));
            return 0;
        } catch (final InvocationTargetException e) {
            return failed(result, e.getCause() == null ? e : e.getCause());
        } catch (final Exception e) {
            return failed(result, e);
        }
    }

    /// Returns the error a scenario JVM wrote for the result file, or that it wrote none.
    static String error(final Path result) {
        Path error = Path.of(result + ERROR_SUFFIX);
        try {
            return Files.exists(error) ? Files.readString(error).strip() : "it wrote no error";
        } catch (final IOException e) {
            return "its error cannot be read: " + e;
        }
    }

    private static int failed(final Path result, final Throwable error) {
        try {
            Files.writeString(Path.of(result + ERROR_SUFFIX), error.toString());
        } catch (final IOException e) {
            error.addSuppressed(e);
        }
        return 1;
    }

    private static Map<String, String> point(final Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Map<String, String> point = new TreeMap<>();
        properties.stringPropertyNames().forEach(name -> point.put(name, properties.getProperty(name, "")));
        return point;
    }

    static Map<String, Object> json(final ScenarioResult result) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("metrics", result.metrics().stream().map(ScenarioMain::metric).toList());
        json.put("bounds", result.bounds().stream().map(ScenarioMain::bound).toList());
        json.put("factors", result.factors().stream().map(ScenarioMain::factor).toList());
        // the collector this JVM chose, a case's GC (design.md, section 12.4)
        json.put("gc", java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream()
            .map(java.lang.management.GarbageCollectorMXBean::getName).toList());
        return json;
    }

    private static Map<String, Object> metric(final ScenarioMetric metric) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("name", metric.name());
        json.put("kind", metric.kind());
        json.put("unit", metric.unit());
        json.put("value", metric.value());
        return json;
    }

    private static Map<String, Object> bound(final ScenarioBound bound) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("metric", bound.metric());
        json.put("limit", bound.limit());
        return json;
    }

    private static Map<String, Object> factor(final ScenarioFactor factor) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("metric", factor.metric());
        json.put("reference", new TreeMap<>(factor.reference()));
        json.put("max", factor.max());
        return json;
    }
}
