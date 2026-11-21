/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import com.tngtech.archunit.core.importer.Location;
import com.tngtech.archunit.junit.LocationProvider;

/**
 * The classes the architecture gate checks: the module's own main classes, from the directory the gate's execution
 * names in the system property {@value #CLASSES_PROPERTY}, and nothing from the class path.
 *
 * <p>ArchUnit asks for them before it runs any rule of the class, so this is also where the gate refuses an
 * ArchUnit or JUnit Platform configuration that would change what the shared rules report: an
 * {@code archunit.properties} or an {@code archunit_ignore_patterns.txt} on the class path, a JUnit Platform
 * launcher extension registered there ({@code PostDiscoveryFilter}, {@code LauncherSessionListener},
 * {@code LauncherDiscoveryListener}, {@code LauncherInterceptor}), or a system property whose name starts
 * {@code archunit.}. The gate's execution keeps the module's own classes and resources off its class path, so what
 * this finds comes from a dependency or the tests' JVM.
 */
public final class SolisCodeClasses implements LocationProvider {

    /** The system property that names the directory of the module's main classes. */
    public static final String CLASSES_PROPERTY = "soliscode.architecture.classes";

    private static final List<String> CONFIGURATION_FILES = List.of(
        "archunit.properties",
        "archunit_ignore_patterns.txt",
        "META-INF/services/org.junit.platform.launcher.PostDiscoveryFilter",
        "META-INF/services/org.junit.platform.launcher.LauncherSessionListener",
        "META-INF/services/org.junit.platform.launcher.LauncherDiscoveryListener",
        "META-INF/services/org.junit.platform.launcher.LauncherInterceptor");

    private static final String PROPERTY_PREFIX = "archunit.";

    /** Creates the provider; ArchUnit does, for each class that names it. */
    public SolisCodeClasses() {
        // nothing to set up: the directory is read when ArchUnit asks for it
    }

    @Override
    public Set<Location> get(final Class<?> testClass) {
        List<String> problems = new ArrayList<>(configurationFound(testClass.getClassLoader()));
        String directory = System.getProperty(CLASSES_PROPERTY);
        if (directory == null || directory.isBlank()) {
            problems.add("the system property " + CLASSES_PROPERTY + " is not set");
        } else if (!Files.isDirectory(Path.of(directory))) {
            problems.add("the system property " + CLASSES_PROPERTY + " names " + directory
                + ", which is not a directory");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The architecture gate cannot check this module: "
                + String.join("; ", problems) + ". Remove that configuration from the module's dependencies and from"
                + " the tests' JVM; a project's own ArchUnit rules keep theirs in src/test/resources, which the gate"
                + " does not read (soliscode-parent's user guide, the architecture gate).");
        }
        return Set.of(Location.of(Path.of(directory)));
    }

    /**
     * What this JVM holds of an ArchUnit configuration: each configuration file on the class path, and each
     * system property whose name starts {@code archunit.}.
     *
     * @param loader the class loader the rules are loaded by
     * @return a description of each, or an empty list if there is none
     */
    static List<String> configurationFound(final ClassLoader loader) {
        List<String> found = new ArrayList<>();
        for (final String file : CONFIGURATION_FILES) {
            for (final URL url : resources(loader, file)) {
                found.add("found " + url);
            }
        }
        for (final String name : System.getProperties().stringPropertyNames()) {
            if (name.startsWith(PROPERTY_PREFIX)) {
                found.add("found the system property " + name);
            }
        }
        Collections.sort(found);
        return found;
    }

    private static List<URL> resources(final ClassLoader loader, final String name) {
        try {
            return Collections.list(loader.getResources(name));
        } catch (final IOException e) {
            throw new UncheckedIOException("Cannot look for " + name + " on the class path", e);
        }
    }
}
