/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import javax.inject.Inject;

import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/// The release check a child's `release.sh` calls, from its root on the release's tree, after its verify and before
/// its version bump: fails unless each module of the whole build with `.performance` has, on this host's key, a
/// latest full run that passed, compared with its baseline for every case and metric, on a clean tree, by this
/// plugin's version, with no fixture, not followed by a failed run, and on `HEAD` or a commit since which no `src/`,
/// POM or `.mvn/` file changed (soliscode-parent's docs/design/performance/design.md, sections 9.2 and 12.5). It runs
/// once, at the root, compiles nothing and reads no fixture.
@Mojo(name = "release-check", aggregator = true, threadSafe = true)
public final class ReleaseCheckMojo extends AbstractMojo {

    /// The plugin's key in a module's model, whose configuration the check reads.
    static final String PLUGIN = "com.soliscode:soliscode-performance-maven-plugin";

    /// The build's categories that run less than the full suite, which a release's check does not rest on
    /// (soliscode-parent's docs/design/reference/categories.md, section 2.4).
    static final List<String> LIGHTER = List.of("soliscode-iterate", "soliscode-merge");

    /// The plugin, for its version.
    @Parameter(defaultValue = "${plugin}", readonly = true, required = true)
    private PluginDescriptor plugin;

    private final MavenSession session;

    /// Creates the goal for the build Maven runs it on.
    ///
    /// @param currentSession the build
    @Inject
    public ReleaseCheckMojo(final MavenSession currentSession) {
        this.session = currentSession;
    }

    @Override
    public void execute() throws MojoFailureException {
        Optional<String> lighter = lighter(session.getRequest());
        if (lighter.isPresent()) {
            throw new MojoFailureException("soliscode-performance:release-check refuses a build of a lighter category,"
                + " -P " + lighter.get() + ": a release's check rests on the full suite. Run it without the profile"
                + " (soliscode-parent's docs/design/reference/categories.md, section 2.4).");
        }
        try {
            PerformanceProperties.values(strings(session.getUserProperties()), strings(session.getSystemProperties()),
                Set.of(), "release-check");
            Path root = Path.of(session.getExecutionRootDirectory());
            MavenLog log = new MavenLog(getLog());
            Machine machine = Machine.real();
            Path java = Path.of(System.getProperty("java.home"), "bin", "java");
            ReleaseCheck.KeySource keys = module -> new HostKeyMojo.HostKeys(module.name(), module.basedir(),
                module.buildDirectory(), log, Launcher.process(), java, machine.host())
                .key(module.jvmOptions(), module.hostFactors(), module.cpuSet(), "raw-release-check").key();
            new ReleaseCheck(root, candidates(root), narrowing(session.getRequest()), version(), keys, log).check();
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        }
    }

    /// The first of the lighter categories' profiles the build asks for, if it asks for one (with -P, in
    /// .mvn/maven.config or in the settings' active profiles).
    static Optional<String> lighter(final MavenExecutionRequest request) {
        return request.getActiveProfiles().stream().map(String::strip).filter(LIGHTER::contains).findFirst();
    }

    /// The switch that narrows the build to some of its modules, if one does.
    static Optional<String> narrowing(final MavenExecutionRequest request) {
        if (!request.isRecursive()) {
            return Optional.of("-N (a non-recursive build)");
        }
        if (!request.getSelectedProjects().isEmpty() || !request.getExcludedProjects().isEmpty()) {
            return Optional.of("-pl (selected or excluded modules)");
        }
        if (request.getResumeFrom() != null && !request.getResumeFrom().isBlank()) {
            return Optional.of("-rf (a resumed build)");
        }
        return Optional.empty();
    }

    /// Every module of the build, with the plugin's configuration in its own model, which `run` reads.
    List<ReleaseCheck.Candidate> candidates(final Path root) {
        List<ReleaseCheck.Candidate> candidates = new ArrayList<>();
        for (final MavenProject project : session.getProjects()) {
            Path basedir = project.getBasedir().toPath();
            String path = root.relativize(basedir).toString();
            Optional<Xpp3Dom> configuration = Optional.ofNullable(project.getPlugin(PLUGIN))
                .map(Plugin::getConfiguration).filter(Xpp3Dom.class::isInstance).map(Xpp3Dom.class::cast);
            candidates.add(new ReleaseCheck.Candidate(project.getArtifactId(), path.isEmpty() ? "." : path, basedir,
                Path.of(project.getBuild().getDirectory()), values(configuration, "jvmOptions"),
                pairs(configuration, "hostFactors"), configuration.map(dom -> dom.getChild("cpuSet"))
                    .map(Xpp3Dom::getValue).map(String::strip).filter(set -> !set.isEmpty()),
                Optional.ofNullable(project.getFile()).map(file -> file.getName()).orElse("pom.xml")));
        }
        return candidates;
    }

    private static List<String> values(final Optional<Xpp3Dom> configuration, final String name) {
        List<String> values = new ArrayList<>();
        configuration.map(dom -> dom.getChild(name)).ifPresent(list -> {
            for (final Xpp3Dom child : list.getChildren()) {
                Optional.ofNullable(child.getValue()).map(String::strip).ifPresent(values::add);
            }
        });
        return values;
    }

    private static Map<String, String> pairs(final Optional<Xpp3Dom> configuration, final String name) {
        Map<String, String> pairs = new LinkedHashMap<>();
        configuration.map(dom -> dom.getChild(name)).ifPresent(map -> {
            for (final Xpp3Dom child : map.getChildren()) {
                pairs.put(child.getName(), Optional.ofNullable(child.getValue()).map(String::strip).orElse(""));
            }
        });
        return pairs;
    }

    /// The plugin's version, which Maven injects; `unknown` where nothing did (the goal's own tests).
    private String version() {
        return Optional.ofNullable((Object) plugin).map(descriptor -> ((PluginDescriptor) descriptor).getVersion())
            .orElse("unknown");
    }

    private static Map<String, String> strings(final Properties properties) {
        Map<String, String> strings = new TreeMap<>();
        properties.stringPropertyNames().forEach(name -> strings.put(name, properties.getProperty(name, "")));
        return strings;
    }
}
