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

import javax.inject.Inject;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/// Runs the performance gate on a module with `.performance`: builds it through `test-compile` with every gate that
/// runs up to that phase, then runs its JMH benchmarks and scenarios in a JVM of its own on its test class path, and
/// reads what they measured (soliscode-parent's docs/design/performance/design.md, section 3). Run it on its own
/// command, `mvn soliscode-performance:run`, never in a build's phases; a module without `.performance` is skipped.
@Mojo(name = "run", requiresDependencyResolution = ResolutionScope.TEST, threadSafe = true)
@Execute(phase = LifecyclePhase.TEST_COMPILE)
public final class RunMojo extends AbstractMojo {

    /// The JVM options of the module's benchmarks: the runner's, every JMH fork's and every scenario JVM's.
    @Parameter
    private List<String> jvmOptions = new ArrayList<>();

    /// The module's JMH settings where a benchmark sets none: `mode`, `forks`, `warmupIterations`,
    /// `measurementIterations`, `time`, `threads`, `timeUnit`. They are not overrides.
    @Parameter
    private Map<String, String> defaults = new HashMap<>();

    private final MavenProject project;
    private final MavenSession session;

    /// Creates the goal for the module Maven runs it on.
    ///
    /// @param currentProject the module
    /// @param currentSession the build
    @Inject
    public RunMojo(final MavenProject currentProject, final MavenSession currentSession) {
        this.project = currentProject;
        this.session = currentSession;
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        try {
            new ModuleRun(module(), new MavenLog(getLog()), Launcher.process(),
                Path.of(System.getProperty("java.home"), "bin", "java")).run();
        } catch (final GateException e) {
            throw new MojoFailureException(e.getMessage(), e);
        } catch (final RunFailureException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    Module module() throws MojoExecutionException {
        try {
            return new Module(project.getArtifactId(), project.getBasedir().toPath(),
                Path.of(project.getBuild().getDirectory()), project.getTestClasspathElements(),
                strings(session.getUserProperties()), strings(session.getSystemProperties()), staleModules(),
                jvmOptions, defaults,
                List.of(project.getBuild().getTestOutputDirectory(), project.getBuild().getOutputDirectory()),
                compileSkipped(), ownClassesStale());
        } catch (final DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("the module's test class path is not resolved: " + e.getMessage(), e);
        }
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
