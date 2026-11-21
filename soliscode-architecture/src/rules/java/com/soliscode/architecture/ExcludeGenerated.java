/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture;

import java.nio.file.Path;
import java.util.regex.Pattern;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;

/**
 * Leaves generated classes out of the import: a class in a package with a part named {@code generated},
 * {@code artiogen} or {@code jmh_generated}, the packages SBE, Artio and JMH write into, and the packages the
 * coverage gate leaves out too. Only the part of a class file's location below the classes directory (the one
 * {@value SolisCodeClasses#CLASSES_PROPERTY} names) is matched, as JaCoCo matches its patterns, so that a module
 * checked out under a directory of one of those names is checked like any other.
 */
public final class ExcludeGenerated implements ImportOption {

    private static final Pattern GENERATED = Pattern.compile("(?:.*/)?(?:generated|artiogen|jmh_generated)/.*");

    private final String classes;

    /** Creates the option; ArchUnit does, for each class that names it. */
    public ExcludeGenerated() {
        String directory = System.getProperty(SolisCodeClasses.CLASSES_PROPERTY, "");
        this.classes = directory.isBlank() ? "" : Location.of(Path.of(directory)).asURI().toString();
    }

    @Override
    public boolean includes(final Location location) {
        String uri = location.asURI().toString();
        String below = !classes.isEmpty() && uri.startsWith(classes) ? uri.substring(classes.length()) : uri;
        return !GENERATED.matcher(below.startsWith("/") ? below.substring(1) : below).matches();
    }
}
