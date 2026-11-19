package com.soliscode.performance.plugin;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// What a run needs of the module and the build, taken from Maven's model in the goal.
///
/// @param name the module's artifact id, which the gate's log lines name
/// @param basedir the module's directory, where `.performance` turns the gate on
/// @param buildDirectory the module's build directory, `target`
/// @param testClasspath the module's test class path, which the runner runs on
/// @param commandLine the build's user properties, from `-D`
/// @param jvm the JVM's system properties
/// @param staleModules the modules of the same build on the class path that this build did not build
/// @param jvmOptions the JVM options the module declares for its benchmarks
/// @param defaults the JMH defaults the module declares
/// @param outputs the module's own output directories, test classes first
/// @param compileSkipped whether a compile is skipped: `maven.test.skip` or `maven.main.skip`, or the compiler's
///                       own `skip` or `skipMain`, so that the run would measure an earlier build's classes
/// @param ownClassesStale whether the module's own classes or test classes are older than its sources: a compile
///                        was skipped (`maven.main.skip`, a compile's `<skip>`), so they are an earlier build's
/// @param tolerances the module's `<tolerances>`
/// @param hostFactors the module's own host-key factors, `<hostFactors>`
/// @param path the module's path from the build's root, for `-pl` in a re-run command; `.` for the root
/// @param plugin the plugin's version, which the result records
/// @param cpuSet the module's `cpuSet`, the CPUs its launches are pinned to on Linux, if it sets one
record Module(String name, Path basedir, Path buildDirectory, List<String> testClasspath,
              Map<String, String> commandLine, Map<String, String> jvm, List<String> staleModules,
              List<String> jvmOptions, Map<String, String> defaults, List<String> outputs,
              boolean compileSkipped, boolean ownClassesStale, Map<String, String> tolerances,
              Map<String, String> hostFactors, String path, String plugin, Optional<String> cpuSet) {


    Module {
        testClasspath = List.copyOf(testClasspath);
        commandLine = Map.copyOf(commandLine);
        jvm = Map.copyOf(jvm);
        staleModules = List.copyOf(staleModules);
        jvmOptions = List.copyOf(jvmOptions);
        defaults = Map.copyOf(defaults);
        outputs = List.copyOf(outputs);
        tolerances = Map.copyOf(tolerances);
        hostFactors = Map.copyOf(hostFactors);
    }

    /// Returns a module with no `cpuSet`.
    static Module of(final String name, final Path basedir, final Path buildDirectory,
                     final List<String> testClasspath, final Map<String, String> commandLine,
                     final Map<String, String> jvm, final List<String> staleModules, final List<String> jvmOptions,
                     final Map<String, String> defaults, final List<String> outputs, final boolean compileSkipped,
                     final boolean ownClassesStale, final Map<String, String> tolerances,
                     final Map<String, String> hostFactors, final String path, final String plugin) {
        return new Module(name, basedir, buildDirectory, testClasspath, commandLine, jvm, staleModules, jvmOptions,
            defaults, outputs, compileSkipped, ownClassesStale, tolerances, hostFactors, path, plugin,
            Optional.empty());
    }
}
