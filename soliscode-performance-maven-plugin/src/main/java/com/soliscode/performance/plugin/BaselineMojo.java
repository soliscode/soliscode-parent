/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import javax.inject.Inject;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.project.MavenProject;

/// Writes a module's baseline for its latest run's host key, `src/performance/baselines/<host key>.json`, with
/// `-Dsoliscode.performance.baseline=record`, `update` or `accept`, or removes the one for
/// `-Dsoliscode.performance.hostKey` with `remove` (soliscode-parent's docs/design/performance/design.md, section 7.2).
/// It compiles and measures nothing; a module without `.performance` is skipped. The change is then a commit the user
/// reviews.
@Mojo(name = "baseline", threadSafe = true)
public final class BaselineMojo extends AbstractMojo {

    private final MavenProject project;
    private final MavenSession session;

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    @Inject
    public BaselineMojo(final MavenProject currentProject, final MavenSession currentSession) {
        this.project = currentProject;
        this.session = currentSession;
    }

    @Override
    public void execute() throws MojoFailureException {
        try {
            Map<String, String> values = PerformanceProperties.values(strings(session.getUserProperties()),
                strings(session.getSystemProperties()), Set.of("baseline", "hostKey"), "baseline");
            Path basedir = project.getBasedir().toPath();
            if (!Files.exists(basedir.resolve(ModuleRun.MARKER))) {
                getLog().info("soliscode-performance: " + project.getArtifactId() + ": no " + ModuleRun.MARKER
                    + " file, so the gate does not run on this module");
                return;
            }
            String action = Optional.ofNullable(values.get("baseline")).orElseThrow(() -> new GateException(
                "soliscode-performance: " + project.getArtifactId() + ": the baseline goal needs "
                    + "-Dsoliscode.performance.baseline=" + String.join("|", BaselineUpdate.ACTIONS)));
            new BaselineUpdate(basedir, Path.of(project.getBuild().getDirectory()), project.getArtifactId(),
                new MavenLog(getLog())).apply(action, Optional.ofNullable(values.get("hostKey")));
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        }
    }

    private static Map<String, String> strings(final Properties properties) {
        Map<String, String> strings = new TreeMap<>();
        properties.stringPropertyNames().forEach(name -> strings.put(name, properties.getProperty(name, "")));
        return strings;
    }
}
