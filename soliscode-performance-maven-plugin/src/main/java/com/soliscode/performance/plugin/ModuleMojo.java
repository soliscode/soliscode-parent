/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.nio.file.Path;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/// The goals that run on one module's benchmarks, `run` and `compare`: the module's plugin configuration they share
/// (its JVM options, JMH defaults, tolerances, host factors and CPU set), and the module as the gate sees it, its test
/// class path, its properties, its stale siblings and its skipped compiles (design.md, sections 3, 4 and 12.6).
public abstract class ModuleMojo extends AbstractMojo {

    /// The JVM options of the module's benchmarks: the runner's, every JMH fork's and every scenario JVM's.
    @Parameter
    private List<String> jvmOptions = new ArrayList<>();

    /// The module's JMH settings where a benchmark sets none: `mode`, `forks`, `warmupIterations`,
    /// `measurementIterations`, `time`, `threads`, `timeUnit`. They are not overrides.
    @Parameter
    private Map<String, String> defaults = new HashMap<>();

    /// The module's tolerances for the comparison with its baseline: `time`, `allocation`, `loss`, each up to the
    /// gate's ceiling.
    @Parameter
    private Map<String, String> tolerances = new HashMap<>();

    /// The module's own host-key factors, by name and value, such as an idle mode.
    @Parameter
    private Map<String, String> hostFactors = new HashMap<>();

    /// The CPUs the module's launches are pinned to on Linux with `taskset -c`, such as `2-5`; keyed as `cpu.set`.
    @Parameter
    private String cpuSet = "";

    /// The plugin, for its version.
    @Parameter(defaultValue = "${plugin}", readonly = true, required = true)
    private PluginDescriptor plugin;

    private final MavenProject project;
    private final MavenSession session;

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    protected ModuleMojo(final MavenProject currentProject, final MavenSession currentSession) {
        this.project = currentProject;
        this.session = currentSession;
    }

    /// The module's artifact id, for the goal's failure message.
    String artifactId() {
        return project.getArtifactId();
    }

    Module module() throws MojoExecutionException {
        try {
            return new Module(project.getArtifactId(), project.getBasedir().toPath(),
                Path.of(project.getBuild().getDirectory()), project.getTestClasspathElements(),
                strings(session.getUserProperties()), strings(session.getSystemProperties()), staleModules(),
                jvmOptions, defaults,
                List.of(project.getBuild().getTestOutputDirectory(), project.getBuild().getOutputDirectory()),
                compileSkipped(), ownClassesStale(), tolerances, hostFactors, path(), version(),
                Optional.of(cpuSet).filter(set -> !set.isBlank()),
                Optional.ofNullable(project.getFile()).map(file -> file.getName()).orElse("pom.xml"));
        } catch (final DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("the module's test class path is not resolved: " + e.getMessage(), e);
        }
    }

    /// The plugin's version, which Maven injects; `unknown` where nothing did (the goal's own tests).
    private String version() {
        return Optional.ofNullable((Object) plugin).map(descriptor -> ((PluginDescriptor) descriptor).getVersion())
            .orElse("unknown");
    }

    /// The module's path from the build's root, for `-pl`.
    private String path() {
        Path root = Optional.ofNullable(session.getExecutionRootDirectory()).map(Path::of)
            .orElse(project.getBasedir().toPath());
        String relative = root.relativize(project.getBasedir().toPath()).toString();
        return relative.isEmpty() ? "." : relative;
    }

    private List<String> staleModules() {
        Map<String, StaleModules.ReactorModule> reactor = new TreeMap<>();
        for (final MavenProject module : session.getAllProjects()) {
            reactor.put(module.getGroupId() + ":" + module.getArtifactId(), new StaleModules.ReactorModule(
                Path.of(module.getBuild().getDirectory()), Path.of(module.getBuild().getOutputDirectory()),
                paths(module.getCompileSourceRoots()), Path.of(module.getBuild().getTestOutputDirectory()),
                paths(module.getTestCompileSourceRoots())));
        }
        Set<String> built = new HashSet<>();
        for (final MavenProject module : session.getProjects()) {
            built.add(module.getGroupId() + ":" + module.getArtifactId());
        }
        List<Map.Entry<String, Optional<Path>>> classpath = new ArrayList<>();
        for (final Artifact artifact : project.getArtifacts()) {
            classpath.add(new SimpleImmutableEntry<>(artifact.getGroupId() + ":" + artifact.getArtifactId(),
                Optional.ofNullable(artifact.getFile()).map(File::toPath)));
        }
        return StaleModules.find(reactor, built, classpath);
    }

    /// Whether a compile is skipped: `maven.test.skip` or `maven.main.skip`, or the compiler's own `skip` (its test
    /// compile) or `skipMain`, at plugin level or in `default-testCompile` or `default-compile`.
    private boolean compileSkipped() {
        Plugin compiler = project.getPlugin("org.apache.maven.plugins:maven-compiler-plugin");
        return property("maven.test.skip") || property("maven.main.skip")
            || (compiler != null && (configured(Optional.ofNullable(compiler.getConfiguration()), "skip")
                || configured(Optional.ofNullable(compiler.getConfiguration()), "skipMain")
                || configured(execution(compiler, "default-testCompile"), "skip")
                || configured(execution(compiler, "default-compile"), "skipMain")));
    }

    /// A property as the compiler reads it: the command line's, else the JVM's, else the module's.
    private boolean property(final String name) {
        String value = session.getUserProperties().getProperty(name, session.getSystemProperties().getProperty(name,
            project.getProperties().getProperty(name, "false")));
        return Boolean.parseBoolean(value.strip());
    }

    private static Optional<Object> execution(final Plugin plugin, final String id) {
        return Optional.ofNullable(plugin.getExecutionsAsMap().get(id)).map(PluginExecution::getConfiguration);
    }

    /// Whether a configuration sets the parameter true, as a literal or through a property of the module's.
    private boolean configured(final Optional<Object> configuration, final String parameter) {
        if (!(configuration.orElse("") instanceof Xpp3Dom dom) || dom.getChild(parameter) == null) {
            return false;
        }
        String value = String.valueOf(dom.getChild(parameter).getValue()).strip();
        if (value.startsWith("${") && value.endsWith("}")) {
            return property(value.substring(2, value.length() - 1));
        }
        return Boolean.parseBoolean(value);
    }

    /// The module's own freshness, as a sibling's is checked: its main and its test classes against their sources.
    private boolean ownClassesStale() {
        return StaleModules.olderThanSources(paths(project.getCompileSourceRoots()),
                Path.of(project.getBuild().getOutputDirectory()))
            || StaleModules.olderThanSources(paths(project.getTestCompileSourceRoots()),
                Path.of(project.getBuild().getTestOutputDirectory()));
    }

    private static List<Path> paths(final List<String> roots) {
        return roots.stream().map(Path::of).toList();
    }

    private static Map<String, String> strings(final Properties properties) {
        Map<String, String> strings = new TreeMap<>();
        properties.stringPropertyNames().forEach(name -> strings.put(name, properties.getProperty(name, "")));
        return strings;
    }
}
