/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.inject.Inject;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.ProjectSorter;

/// The A/B comparison of a module with `.performance`: builds it through `test-compile`, runs its cases under two of
/// its declared configurations, interleaved over N rounds, and compares B's medians with A's by the rules per kind
/// (soliscode-parent's docs/design/performance/design.md, sections 10 and 12.6). Its verdict is a report, under
/// `target/soliscode-performance/compare/`: it writes no run record and no baseline, and the goal fails only on a
/// configuration error. Run it as `mvn soliscode-performance:compare -Dsoliscode.performance.configurations=a,b
/// -Dsoliscode.performance.runs=N`.
@Mojo(name = "compare", requiresDependencyResolution = ResolutionScope.TEST, threadSafe = true)
@Execute(phase = LifecyclePhase.TEST_COMPILE)
public final class CompareMojo extends ModuleMojo {

    /// The key, in the build's data, that says a module of it compared.
    private static final String COMPARED = "soliscode-performance.compared";

    /// The module's comparison configurations, by id to class: each a `ComparisonConfiguration` of its test sources.
    @Parameter
    private Map<String, String> configurations = new HashMap<>();

    /// The rules B's median is judged against A's by, per kind: `<kind>.relative` and `<kind>.absolute` for `time`,
    /// `rate`, `allocation` and `loss`; a kind not named keeps D-5's tolerance.
    @Parameter
    private Map<String, String> comparisonRules = new HashMap<>();

    private final MavenProject project;
    private final MavenSession session;

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    @Inject
    public CompareMojo(final MavenProject currentProject, final MavenSession currentSession) {
        super(currentProject, currentSession);
        this.project = currentProject;
        this.session = currentSession;
    }

    /// The line that ends a build in which no module compared, at its last module: the build's data says whether an
    /// earlier one did, and records this one's comparison for the later ones.
    static Optional<String> closing(final Map<String, Object> data, final boolean compared, final boolean last,
                                    final Selection selection) {
        if (compared) {
            data.put(COMPARED, true);
        }
        if (!last || data.containsKey(COMPARED)) {
            return Optional.empty();
        }
        return Optional.of("soliscode-performance: compare: no " + (selection == Selection.ALL ? "module of the build"
            : "selected module") + " has .performance and both configurations, so nothing was compared");
    }

    /// Whether the module is the build's last, which a build that is not parallel ends on.
    private boolean last() {
        return last(session.getProjects().stream().map(MavenProject::getBasedir).toList(), project.getBasedir());
    }

    /// Whether the module of the base directory is the last of the build's, in its order.
    static boolean last(final List<File> basedirs, final File basedir) {
        return !basedirs.isEmpty() && basedirs.getLast().equals(basedir);
    }

    /// Refuses a parallel build (`-T`): two modules' comparisons at once would load each other's measurements and
    /// could contend for what their configurations start, and interleaving is the noise control only within one
    /// comparison (design.md, section 12.6).
    static void refuseParallel(final boolean parallel) throws GateException {
        if (parallel) {
            throw new GateException("soliscode-performance: compare: configuration error: a parallel build (-T) would "
                + "run two modules' comparisons at once, each loading the other's measurements: run without -T");
        }
    }

    /// Whether the module is one the build selected with `-pl`, or every module compares.
    private Selection selection() {
        return Selection.of(session.getRequest().getSelectedProjects(),
            Path.of(Optional.ofNullable(session.getRequest().getBaseDirectory()).orElse(".")),
            sorted().stream().map(CompareMojo::project).toList(), project(project));
    }

    /// The whole reactor, sorted as Maven sorts it before it resolves the selectors (before `-pl` and its exclusions
    /// trim it); the build's own projects, which hold Maven's choices, where it cannot be sorted again.
    private List<MavenProject> sorted() {
        try {
            return new ProjectSorter(session.getAllProjects()).getSortedProjects();
        } catch (final Exception e) {
            // its cycle and duplicate exceptions, by their common type: Maven does not export plexus-utils, which
            // holds the first, to a plugin, so naming it would fail to load this class
            return session.getProjects();
        }
    }

    private static Selection.Project project(final MavenProject module) {
        return new Selection.Project(module.getGroupId(), module.getArtifactId(), module.getBasedir().toPath(),
            Optional.ofNullable(module.getFile()).map(File::toPath).orElse(module.getBasedir().toPath()
                .resolve("pom.xml")));
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        try {
            refuseParallel(session.isParallel());
            Optional<CompareSummary> compared = new ModuleCompare(module(), configurations, comparisonRules,
                new MavenLog(getLog()), Launcher.process(), Path.of(System.getProperty("java.home"), "bin", "java"),
                Machine.real(), selection()).run();
            closing(session.getRequest().getData(), compared.isPresent(), last(), selection())
                .ifPresent(getLog()::info);
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        } catch (final RunFailureException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }
}
