/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Set;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RunMojoTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("The goal reads the module, its properties and its stale siblings from Maven's model")
    void readsTheModule() throws Exception {
        MavenProject lib = project("lib");
        MavenProject bench = project("bench");
        DefaultArtifactHandler handler = new DefaultArtifactHandler("jar");
        handler.setAddedToClasspath(true);
        Artifact libJar = new DefaultArtifact("com.soliscode.it", "lib", "1", "compile", "jar", null, handler);
        libJar.setFile(new File("/m2/lib-1.jar"));
        bench.setArtifacts(Set.of(libJar));
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.getUserProperties().setProperty("soliscode.performance.include", "x");
        MavenSession session = session(request, bench, List.of(lib, bench));

        Module module = new RunMojo(bench, session).module();

        assertThat(module.name()).isEqualTo("bench");
        assertThat(module.basedir()).isEqualTo(directory.resolve("bench"));
        assertThat(module.buildDirectory()).isEqualTo(directory.resolve("bench/target"));
        assertThat(module.commandLine()).containsEntry("soliscode.performance.include", "x");
        assertThat(module.staleModules()).containsExactly("com.soliscode.it:lib");
        assertThat(module.compileSkipped()).isFalse();
        assertThat(module.ownClassesStale()).isFalse();
        request.getUserProperties().setProperty("maven.test.skip", "true");
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isTrue();
        request.getUserProperties().setProperty("maven.test.skip", "no");
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isFalse();
        request.getUserProperties().remove("maven.test.skip");
        request.getUserProperties().setProperty("maven.main.skip", "true");
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isTrue();
        request.getUserProperties().remove("maven.main.skip");
        assertThat(module.outputs()).containsExactly(directory.resolve("bench/target/test-classes").toString(),
            directory.resolve("bench/target/classes").toString());
        assertThat(module.testClasspath()).contains(directory.resolve("bench/target/test-classes").toString(),
            "/m2/lib-1.jar");
    }

    @Test
    @DisplayName("The goal skips a module without .performance, and fails on an unknown switch")
    void executes() throws Exception {
        MavenProject bench = project("bench");
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        RunMojo mojo = new RunMojo(bench, session(request, bench, List.of(bench)));

        mojo.execute();

        request.getUserProperties().setProperty("soliscode.performance.skip", "true");
        assertThatThrownBy(mojo::execute).isInstanceOf(MojoFailureException.class)
            .hasMessageContaining("no property soliscode.performance.skip");
    }

    @Test
    @DisplayName("The goal finds a compile skipped by the compiler's own configuration, literal or a property")
    void compilerSkip() throws Exception {
        MavenProject bench = project("skip");
        Plugin compiler = new Plugin();
        compiler.setGroupId("org.apache.maven.plugins");
        compiler.setArtifactId("maven-compiler-plugin");
        PluginExecution testCompile = new PluginExecution();
        testCompile.setId("default-testCompile");
        compiler.addExecution(testCompile);
        bench.getBuild().addPlugin(compiler);
        MavenSession session = session(new DefaultMavenExecutionRequest(), bench, List.of(bench));
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isFalse();

        testCompile.setConfiguration(dom("skip", "true"));
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isTrue();

        testCompile.setConfiguration(dom("skip", "${skipBenchmarks}"));
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isFalse();
        bench.getProperties().setProperty("skipBenchmarks", "true");
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isTrue();

        testCompile.setConfiguration(null);
        compiler.setConfiguration(dom("skipMain", "true"));
        assertThat(new RunMojo(bench, session).module().compileSkipped()).isTrue();
    }

    private static Xpp3Dom dom(final String parameter, final String value) {
        Xpp3Dom configuration = new Xpp3Dom("configuration");
        Xpp3Dom child = new Xpp3Dom(parameter);
        child.setValue(value);
        configuration.addChild(child);
        return configuration;
    }

    @Test
    @DisplayName("The goal finds the module's own classes older than its sources")
    void ownClassesOlderThanSources() throws Exception {
        MavenProject bench = project("stale");
        Path sources = Files.createDirectories(directory.resolve("stale/src/test/java"));
        Path classes = Files.createDirectories(directory.resolve("stale/target/test-classes"));
        Files.setLastModifiedTime(Files.writeString(classes.resolve("B.class"), "x"), FileTime.fromMillis(1_000));
        Files.setLastModifiedTime(Files.writeString(sources.resolve("B.java"), "class B {}"),
            FileTime.fromMillis(2_000));
        bench.addTestCompileSourceRoot(sources.toString());

        Module module = new RunMojo(bench, session(new DefaultMavenExecutionRequest(), bench, List.of(bench)))
            .module();

        assertThat(module.ownClassesStale()).isTrue();
    }

    private MavenProject project(final String name) throws IOException {
        Model model = new Model();
        model.setGroupId("com.soliscode.it");
        model.setArtifactId(name);
        model.setVersion("1");
        MavenProject project = new MavenProject(model);
        Path basedir = Files.createDirectories(directory.resolve(name));
        project.setFile(basedir.resolve("pom.xml").toFile());
        project.getBuild().setDirectory(basedir.resolve("target").toString());
        project.getBuild().setOutputDirectory(basedir.resolve("target/classes").toString());
        project.getBuild().setTestOutputDirectory(basedir.resolve("target/test-classes").toString());
        return project;
    }

    @SuppressWarnings("deprecation")
    private static MavenSession session(final MavenExecutionRequest request, final MavenProject current,
                                        final List<MavenProject> all) {
        MavenSession session = new MavenSession(null, request, new DefaultMavenExecutionResult(), all);
        session.setAllProjects(all);
        session.setProjects(List.of(current));
        session.setCurrentProject(current);
        return session;
    }
}
