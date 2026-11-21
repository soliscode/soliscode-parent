/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;

import javax.inject.Inject;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import com.soliscode.performance.plugin.fixture.FixtureSource;

/// Runs the performance gate on a module with `.performance`: builds it through `test-compile` with every gate that
/// runs up to that phase, runs its JMH benchmarks and scenarios in a JVM of its own on its test class path, compares
/// what they measured with the module's limits and its baseline for the host's key, and writes the result
/// (soliscode-parent's docs/design/performance/design.md, sections 3 to 7). A failed run fails the build; a passed or
/// not checked one does not. Run it on its own command, `mvn soliscode-performance:run`, never in a build's phases; a
/// module without `.performance` is skipped.
@Mojo(name = "run", requiresDependencyResolution = ResolutionScope.TEST, threadSafe = true)
@Execute(phase = LifecyclePhase.TEST_COMPILE)
public final class RunMojo extends ModuleMojo {

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    @Inject
    public RunMojo(final MavenProject currentProject, final MavenSession currentSession) {
        super(currentProject, currentSession);
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        try {
            Optional<Outcome> outcome = new ModuleRun(module(), new MavenLog(getLog()), Launcher.process(),
                Path.of(System.getProperty("java.home"), "bin", "java"), fixtureSources(), Machine.real()).run();
            if (outcome.isPresent() && outcome.get().failed()) {
                throw new MojoFailureException("soliscode-performance: " + artifactId() + ": "
                    + outcome.get().line() + ": see the failed checks above");
            }
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        } catch (final RunFailureException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    /// The fixture sources on the plugin's own class path: only the fixtures jar, as the plugin's dependency, has one.
    private static List<FixtureSource> fixtureSources() {
        List<FixtureSource> sources = new ArrayList<>();
        ServiceLoader.load(FixtureSource.class, RunMojo.class.getClassLoader()).forEach(sources::add);
        return sources;
    }
}
