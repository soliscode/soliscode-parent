/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/// Finds the modules of the same build on a module's class path whose classes are not this build's: a sibling
/// resolved from the local repository (`-pl core` without `-am`), from an output directory this build did not write,
/// or from classes older than its sources (a compile skipped). What such a run measured is not the commit's code
/// (design.md, section 9.1).
final class StaleModules {

    private StaleModules() {
    }

    /// Returns the stale modules, by `groupId:artifactId`, in order.
    ///
    /// @param reactor every module of the build's reactor, by id
    /// @param built the ids of the modules this build built
    /// @param classpath the module's resolved dependencies, each by id with the file it resolved to; one id may come
    ///                  twice (a sibling's main and `tests` artifacts), and each file is checked on its own
    static List<String> find(final Map<String, ReactorModule> reactor, final Set<String> built,
                             final Collection<Map.Entry<String, Optional<Path>>> classpath) {
        Set<String> stale = new TreeSet<>();
        for (final Map.Entry<String, Optional<Path>> resolved : classpath) {
            String id = resolved.getKey();
            ReactorModule module = reactor.get(id);
            if (module != null && !fresh(built.contains(id), module, resolved.getValue())) {
                stale.add(id);
            }
        }
        return List.copyOf(stale);
    }

    /// A sibling's `tests` artifact (its test classes, or its `-tests` jar) is judged by its test sources, its main
    /// artifact by its main sources.
    private static boolean fresh(final boolean builtHere, final ReactorModule module, final Optional<Path> file) {
        if (!builtHere || file.isEmpty() || !under(file.get(), module.buildDirectory())) {
            return false;
        }
        boolean tests = under(file.get(), module.testOutputDirectory())
            || file.get().getFileName().toString().endsWith("-tests.jar");
        return tests ? !olderThanSources(module.testSourceRoots(), module.testOutputDirectory())
            : !olderThanSources(module.sourceRoots(), module.outputDirectory());
    }

    private static boolean under(final Path path, final Path directory) {
        return path.toAbsolutePath().normalize().startsWith(directory.toAbsolutePath().normalize());
    }

    /// Whether any Java source is newer than every compiled class; a tree that cannot be read counts as newer. Only
    /// `.class` and `.java` files are compared: a resource copied into the classes at every build is not a class.
    static boolean olderThanSources(final List<Path> sourceRoots, final Path output) {
        try {
            FileTime compiled = newest(List.of(output), ".class");
            FileTime sources = newest(sourceRoots, ".java");
            return sources.compareTo(compiled) > 0;
        } catch (final IOException e) {
            return true;
        }
    }

    private static FileTime newest(final List<Path> roots, final String suffix) throws IOException {
        FileTime newest = FileTime.fromMillis(0);
        for (final Path root : roots) {
            if (Files.isDirectory(root)) {
                try (Stream<Path> files = Files.walk(root)) {
                    for (final Path file : files.filter(Files::isRegularFile)
                        .filter(file -> file.getFileName().toString().endsWith(suffix)).toList()) {
                        FileTime modified = Files.getLastModifiedTime(file);
                        newest = modified.compareTo(newest) > 0 ? modified : newest;
                    }
                }
            }
        }
        return newest;
    }

    /// A module of the reactor: where it builds, and where its classes and its sources are.
    ///
    /// @param buildDirectory its build directory, `target`
    /// @param outputDirectory its classes, `target/classes`
    /// @param sourceRoots its main source roots
    /// @param testOutputDirectory its test classes, `target/test-classes`
    /// @param testSourceRoots its test source roots
    record ReactorModule(Path buildDirectory, Path outputDirectory, List<Path> sourceRoots, Path testOutputDirectory,
                         List<Path> testSourceRoots) {

        ReactorModule {
            sourceRoots = List.copyOf(sourceRoots);
            testSourceRoots = List.copyOf(testSourceRoots);
        }
    }
}
