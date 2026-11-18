package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.soliscode.performance.runner.Main;
import com.soliscode.performance.runner.RunRequest;
import com.soliscode.performance.runner.RunnerFiles;

/// One module's run of the gate: refuses an unknown switch, skips a module without `.performance`, names a stale
/// module, starts the runner on the module's test class path with its declared JVM options and no other, and reads
/// what it measured (design.md, sections 3, 4.4, 5.1 and 9.1). The comparison and its outcome follow in #26.
final class ModuleRun {

    /// The file that turns the gate on in a module (design.md, R-60).
    static final String MARKER = ".performance";

    /// The API jar, which the parent's performance profile puts on a module's test class path.
    static final String API = "soliscode-performance-api";

    private final Module module;
    private final LogSink log;
    private final Launcher launcher;
    private final Path java;

    ModuleRun(final Module target, final LogSink sink, final Launcher process, final Path javaExecutable) {
        this.module = target;
        this.log = sink;
        this.launcher = process;
        this.java = javaExecutable;
    }

    /// Runs the module, and returns what was measured; empty for a module the gate does not run on.
    List<MeasuredCase> run() throws GateException, RunFailureException {
        PerformanceProperties properties = PerformanceProperties.read(module.commandLine(), module.jvm());
        if (!Files.exists(module.basedir().resolve(MARKER))) {
            log.info(prefix() + "no " + MARKER + " file, so the gate does not run on this module");
            return List.of();
        }
        if (module.compileSkipped()) {
            throw new GateException(prefix() + "a compile is skipped (maven.test.skip, maven.main.skip, or the "
                + "compiler's skip or skipMain), so the run would measure the classes an earlier build left: remove it "
                + "(-DskipTests, which compiles them, is fine)");
        }
        if (module.ownClassesStale()) {
            throw new GateException(prefix() + "the module's classes are older than its sources, so a compile was "
                + "skipped and the run would measure an earlier build's code: run without maven.main.skip or a "
                + "compile's <skip>");
        }
        for (final String stale : module.staleModules()) {
            log.warn(prefix() + "stale module " + stale + ": its classes are not this build's, so what is measured is "
                + "not the commit's code: run with -am");
        }
        Path raw = module.buildDirectory().resolve("soliscode-performance").resolve("raw");
        String classpath = classpath();
        RunRequest request = new RunRequest(classpath, properties.include(), module.defaults(),
            properties.overrides(), module.jvmOptions(), module.outputs());
        int exit = launch(raw, request);
        if (exit == RunnerFiles.EXIT_CONFIGURATION) {
            throw new GateException(prefix() + "configuration error: " + error(raw));
        }
        if (exit != RunnerFiles.EXIT_MEASURED) {
            throw new RunFailureException(prefix() + "the run failed (exit " + exit + "): " + error(raw)
                + "; the runner's output is in " + raw.resolve(RunnerFiles.RUNNER_LOG));
        }
        RawOutput output = RawOutput.read(raw);
        report(raw, output);
        return output.cases();
    }

    private String classpath() throws GateException {
        if (module.testClasspath().stream().noneMatch(ModuleRun::isApi)) {
            throw new GateException(prefix() + "the module's test class path has no " + API + ": the parent's "
                + "performance profile adds it to a module with " + MARKER + "; is the parent soliscode-parent?");
        }
        return String.join(File.pathSeparator, module.testClasspath());
    }

    /// The API jar, `soliscode-performance-api-<version>.jar`, or its classes in this repository's own build.
    static boolean isApi(final String element) {
        Path path = Path.of(element);
        Path name = path.getFileName();
        return name != null && ((name.toString().startsWith(API + "-") && name.toString().endsWith(".jar"))
            || path.endsWith(Path.of(API, "target", "classes")));
    }

    private int launch(final Path raw, final RunRequest request) throws RunFailureException {
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.addAll(module.jvmOptions());
        command.add("-cp");
        command.add(request.classpath());
        command.add(Main.class.getName());
        command.add(raw.toString());
        try {
            clear(raw);
            request.store(raw.resolve(RunnerFiles.REQUEST));
            return launcher.run(command, raw.resolve(RunnerFiles.RUNNER_LOG));
        } catch (final IOException e) {
            throw new RunFailureException(prefix() + "the runner could not be started: " + e, e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RunFailureException(prefix() + "the run was interrupted", e);
        }
    }

    private void report(final Path raw, final RawOutput output) {
        log.info(prefix() + "measured " + output.cases().size() + " cases; the runner's output is in " + raw);
        for (final MeasuredCase measured : output.cases()) {
            for (final MeasuredMetric metric : measured.metrics()) {
                log.info("  " + measured.id() + " " + metric.name() + " = "
                    + String.format(Locale.ROOT, "%.4g", metric.value()) + " ± "
                    + String.format(Locale.ROOT, "%.4g", metric.error()) + " " + metric.unit() + " ("
                    + metric.samples() + " samples)");
            }
        }
        if (output.coverageAgent()) {
            log.warn(prefix() + "the runner's JVM had JaCoCo's agent, which changes what is measured");
        }
    }

    private static String error(final Path raw) {
        try {
            return Files.readString(raw.resolve(RunnerFiles.ERROR)).strip();
        } catch (final IOException e) {
            return "the runner wrote no error";
        }
    }

    private static void clear(final Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> files = Files.walk(directory)) {
                for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
        Files.createDirectories(directory);
    }

    private String prefix() {
        return "soliscode-performance: " + module.name() + ": ";
    }
}
