/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReleaseCheckMojoTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("Each switch that narrows the build is named; the whole build is not narrowed")
    void narrowing() {
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        assertThat(ReleaseCheckMojo.narrowing(request)).isEmpty();
        request.setRecursive(false);
        assertThat(ReleaseCheckMojo.narrowing(request)).contains("-N (a non-recursive build)");
        request.setRecursive(true);
        request.setSelectedProjects(List.of("core"));
        assertThat(ReleaseCheckMojo.narrowing(request)).contains("-pl (selected or excluded modules)");
        request.setSelectedProjects(List.of());
        request.setExcludedProjects(List.of("!core"));
        assertThat(ReleaseCheckMojo.narrowing(request)).contains("-pl (selected or excluded modules)");
        request.setExcludedProjects(List.of());
        request.setResumeFrom(":core");
        assertThat(ReleaseCheckMojo.narrowing(request)).contains("-rf (a resumed build)");
    }

    @Test
    @DisplayName("A build of a lighter category is refused, naming its profile; the full suite and others are not")
    void lighter() throws Exception {
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        assertThat(ReleaseCheckMojo.lighter(request)).isEmpty();
        request.setActiveProfiles(List.of("soliscode-on-demand", "it-no-performance"));
        assertThat(ReleaseCheckMojo.lighter(request)).isEmpty();
        request.setActiveProfiles(List.of("soliscode-on-demand", "soliscode-merge"));
        assertThat(ReleaseCheckMojo.lighter(request)).contains("soliscode-merge");
        request.setActiveProfiles(List.of("soliscode-iterate"));
        assertThat(ReleaseCheckMojo.lighter(request)).contains("soliscode-iterate");

        request.setBaseDirectory(directory.toFile());
        MavenProject root = project("root", directory);
        assertThatThrownBy(() -> new ReleaseCheckMojo(session(request, List.of(root))).execute())
            .isInstanceOf(MojoFailureException.class)
            .hasMessageContaining("refuses a build of a lighter category, -P soliscode-iterate");
    }

    @Test
    @DisplayName("Each module's options, factors and cpuSet come from the plugin's configuration in its own model")
    void candidates() throws Exception {
        MavenProject root = project("root", directory);
        MavenProject core = project("core", directory.resolve("core"));
        Xpp3Dom configuration = new Xpp3Dom("configuration");
        Xpp3Dom options = new Xpp3Dom("jvmOptions");
        options.addChild(child("jvmOption", " -Xmx256m "));
        configuration.addChild(options);
        Xpp3Dom factors = new Xpp3Dom("hostFactors");
        factors.addChild(child("idleMode", "spin"));
        configuration.addChild(factors);
        configuration.addChild(child("cpuSet", " 2-5 "));
        Plugin plugin = new Plugin();
        plugin.setGroupId("com.soliscode");
        plugin.setArtifactId("soliscode-performance-maven-plugin");
        plugin.setConfiguration(configuration);
        core.getBuild().addPlugin(plugin);

        List<ReleaseCheck.Candidate> candidates = new ReleaseCheckMojo(session(new DefaultMavenExecutionRequest(),
            List.of(root, core))).candidates(directory);

        assertThat(candidates).containsExactly(
            new ReleaseCheck.Candidate("root", ".", directory, directory.resolve("target"), List.of(), Map.of(),
                Optional.empty()),
            new ReleaseCheck.Candidate("core", "core", directory.resolve("core"), directory.resolve("core/target"),
                List.of("-Xmx256m"), Map.of("idleMode", "spin"), Optional.of("2-5")));
    }

    @Test
    @DisplayName("The goal passes a build with no module with .performance, and refuses a property under the prefix")
    void executes() throws Exception {
        MavenProject root = project("root", directory);
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.setBaseDirectory(directory.toFile());

        new ReleaseCheckMojo(session(request, List.of(root))).execute();

        request.getUserProperties().setProperty("soliscode.performance.fixture.host", "h");
        assertThatThrownBy(() -> new ReleaseCheckMojo(session(request, List.of(root))).execute())
            .isInstanceOf(MojoFailureException.class)
            .hasMessageContaining("soliscode-performance:release-check has no property "
                + "soliscode.performance.fixture.host");
        request.getUserProperties().clear();
        request.setRecursive(false);
        assertThatThrownBy(() -> new ReleaseCheckMojo(session(request, List.of(root))).execute())
            .isInstanceOf(MojoFailureException.class).hasMessageContaining("-N (a non-recursive build) narrows");
    }

    private static Xpp3Dom child(final String name, final String value) {
        Xpp3Dom child = new Xpp3Dom(name);
        child.setValue(value);
        return child;
    }

    private static MavenProject project(final String name, final Path basedir) throws IOException {
        Model model = new Model();
        model.setGroupId("com.soliscode.it");
        model.setArtifactId(name);
        model.setVersion("1");
        MavenProject project = new MavenProject(model);
        Files.createDirectories(basedir);
        project.setFile(basedir.resolve("pom.xml").toFile());
        project.getBuild().setDirectory(basedir.resolve("target").toString());
        return project;
    }

    @SuppressWarnings("deprecation")
    private static MavenSession session(final MavenExecutionRequest request, final List<MavenProject> all) {
        MavenSession session = new MavenSession(null, request, new DefaultMavenExecutionResult(), all);
        session.setAllProjects(all);
        session.setProjects(all);
        session.setCurrentProject(all.getFirst());
        return session;
    }
}
