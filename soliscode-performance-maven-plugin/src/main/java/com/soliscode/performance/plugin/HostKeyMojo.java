/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import javax.inject.Inject;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.soliscode.performance.runner.Main;
import com.soliscode.performance.runner.RunnerFiles;

/// Prints this host's key for a module with `.performance`, its readable name, every factor and the values recorded
/// beside it, and writes it to `target/soliscode-performance/host-key.json` (soliscode-parent's
/// docs/design/performance/design.md, sections 3 and 12.4). It measures and compiles nothing: the key's JVM factors
/// come from the plugin's own runner, started in its describe mode with the module's declared options and the `java`
/// `run` starts, so the key is the one `run` computes. It reads no fixture.
@Mojo(name = "host-key", threadSafe = true)
public final class HostKeyMojo extends AbstractMojo {

    /// The file the goal writes, in the gate's directory.
    static final String FILE = "host-key.json";

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    /// The JVM options of the module's benchmarks, as `run` has them.
    @Parameter
    private List<String> jvmOptions = new ArrayList<>();

    /// The module's own host-key factors, as `run` has them.
    @Parameter
    private Map<String, String> hostFactors = new HashMap<>();

    /// The module's `cpuSet`, as `run` has it.
    @Parameter
    private String cpuSet = "";

    private final MavenProject project;
    private final MavenSession session;

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    @Inject
    public HostKeyMojo(final MavenProject currentProject, final MavenSession currentSession) {
        this.project = currentProject;
        this.session = currentSession;
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        try {
            PerformanceProperties.values(strings(session.getUserProperties()), strings(session.getSystemProperties()),
                Set.of(), "host-key");
            new HostKeys(project.getArtifactId(), project.getBasedir().toPath(),
                Path.of(project.getBuild().getDirectory()), new MavenLog(getLog()), Launcher.process(),
                Path.of(System.getProperty("java.home"), "bin", "java"), Machine.real().host())
                .write(jvmOptions, hostFactors, Optional.of(cpuSet).filter(set -> !set.isBlank()));
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        } catch (final RunFailureException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    private static Map<String, String> strings(final Properties properties) {
        Map<String, String> strings = new TreeMap<>();
        properties.stringPropertyNames().forEach(name -> strings.put(name, properties.getProperty(name, "")));
        return strings;
    }

    /// A module's key, and what is recorded beside it.
    ///
    /// @param key the key
    /// @param recorded the values recorded, not keyed
    record Computed(HostKey key, Map<String, String> recorded) {
    }

    /// The goal's work, apart from Maven's model, for its tests.
    ///
    /// @param name the module's artifact id
    /// @param basedir its directory
    /// @param buildDirectory its build directory
    /// @param log the log
    /// @param launcher what starts the runner
    /// @param java the `java` it is started with
    /// @param host the host the factors are read from
    record HostKeys(String name, Path basedir, Path buildDirectory, LogSink log, Launcher launcher, Path java,
                    HostSource host) {

        /// Computes the key, logs it and writes it; a module without `.performance` is skipped.
        void write(final List<String> options, final Map<String, String> project, final Optional<String> set)
            throws GateException, RunFailureException {
            String prefix = "soliscode-performance: " + name + ": ";
            if (!Files.exists(basedir.resolve(ModuleRun.MARKER))) {
                log.info(prefix + "no " + ModuleRun.MARKER + " file, so the gate does not run on this module");
                return;
            }
            Path gate = buildDirectory.resolve(ModuleRun.GATE);
            Computed computed = key(options, project, set, "raw-host-key");
            HostKey key = computed.key();
            Map<String, String> recorded = computed.recorded();
            log.info(prefix + "host key " + key.readableName());
            key.factors().forEach((factor, value) -> log.info("  " + factor + " = " + value));
            recorded.forEach((value, text) -> log.info("  recorded " + value + " = " + text));
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("key", key.readableName());
            json.put("factors", new TreeMap<>(key.factors()));
            json.put("recorded", recorded);
            try {
                Files.createDirectories(gate);
                Files.writeString(gate.resolve(FILE), JSON.writeValueAsString(json) + "\n");
            } catch (final IOException e) {
                throw new RunFailureException(prefix + "the host key cannot be written: " + e, e);
            }
            log.info(prefix + "written to " + gate.resolve(FILE));
        }

        /// Computes the module's key as `run` does: its `cpuSet` checked and probed, the plugin's own runner described
        /// in the gate's directory `raw`, with the module's options, under the pinning.
        Computed key(final List<String> options, final Map<String, String> project, final Optional<String> set,
                     final String raw) throws GateException, RunFailureException {
            String prefix = "soliscode-performance: " + name + ": ";
            CpuSet cpuSet = CpuSet.of(set, host);
            HostKey.RunnerJvm runner = describe(buildDirectory.resolve(ModuleRun.GATE).resolve(raw), options, cpuSet,
                prefix);
            Map<String, String> recorded = new LinkedHashMap<>(HostFactors.recorded(host));
            recorded.put("jvm.version", runner.version());
            recorded.put("cpuSet", cpuSet.recorded());
            return new Computed(HostKey.real(host, runner, options, project, cpuSet), recorded);
        }

        /// Starts the plugin's own runner in its describe mode, with the module's options, and reads its JVM.
        private HostKey.RunnerJvm describe(final Path directory, final List<String> options, final CpuSet cpuSet,
                                           final String prefix) throws RunFailureException {
            // pinned as run's launches are, since a JVM's ergonomics choose its collector by the CPUs it may use
            List<String> command = new ArrayList<>(cpuSet.prefix());
            command.add(java.toString());
            command.addAll(options);
            command.add("-cp");
            command.add(classpath(prefix));
            command.add(Main.class.getName());
            command.add("describe");
            command.add(directory.toString());
            try {
                Files.createDirectories(directory);
                int exit = launcher.run(command, directory.resolve(RunnerFiles.RUNNER_LOG));
                if (exit != RunnerFiles.EXIT_MEASURED) {
                    throw new RunFailureException(prefix + "the runner could not describe its JVM (exit " + exit
                        + "); its output is in " + directory.resolve(RunnerFiles.RUNNER_LOG));
                }
                return HostKey.RunnerJvm.read(directory.resolve(RunnerFiles.RUNNER), prefix);
            } catch (final IOException e) {
                throw new RunFailureException(prefix + "the runner could not describe its JVM: " + e, e);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RunFailureException(prefix + "the host key was interrupted", e);
            }
        }

        /// The plugin's own API jar and JMH, which the runner's class links to.
        private static String classpath(final String prefix) throws RunFailureException {
            List<String> elements = new ArrayList<>();
            for (final Class<?> type : List.of(Main.class, org.openjdk.jmh.runner.Runner.class)) {
                try {
                    elements.add(file(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
                } catch (final URISyntaxException | RuntimeException e) {
                    throw new RunFailureException(prefix + "the plugin's runner cannot be found: " + e, e);
                }
            }
            return String.join(File.pathSeparator, elements);
        }

        /// The jar or directory a class came from. A class loader may name a jar as `jar:file:/x.jar!/`, the address of
        /// its root, as the mutation gate's does; the path wanted is the jar's own.
        static Path file(final URI location) {
            if (!"jar".equals(location.getScheme())) {
                return Path.of(location);
            }
            String jar = location.getRawSchemeSpecificPart();
            int root = jar.indexOf("!/");
            return Path.of(URI.create(root < 0 ? jar : jar.substring(0, root)));
        }
    }
}
