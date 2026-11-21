/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// Whether `compare` runs in a module: a goal on the command line runs in every module of the reactor, and `-am`
/// adds the selected modules' upstream ones, so where the build selects projects (`-pl`) only the selected ones
/// compare (design.md, section 12.6).
enum Selection {

    /// No project is selected: every module with `.performance` that declares both configurations compares.
    ALL,

    /// The module is selected with `-pl`.
    SELECTED,

    /// Projects are selected, and the module is not one of them.
    NOT_SELECTED;

    /// Resolves the build's selectors as Maven does, each to the first project of the whole reactor, in its sorted
    /// order, that it matches (`[groupId]:artifactId`, or a path from the build's base directory to the project's
    /// directory or its POM; a `?` before one is dropped), and says whether the module is one of them: a project
    /// with the same artifact id that `-am` adds is not. Exclusions need nothing: Maven's command line puts `!` and
    /// `-` selectors in a list of their own, never in these, and removes the excluded projects from the build after
    /// it resolves these, so a module that runs the goal is never excluded.
    ///
    /// @param reactor the reactor's projects, every one, in its sorted order, a project ahead of those that depend
    ///                on it
    static Selection of(final List<String> selectors, final Path base, final List<Project> reactor,
                        final Project module) {
        List<String> positive = selectors.stream().map(Selection::optional).filter(selector -> !selector.isEmpty())
            .toList();
        if (positive.isEmpty()) {
            return ALL;
        }
        return positive.stream().anyMatch(selector -> firstIs(selector, base, reactor, module)) ? SELECTED
            : NOT_SELECTED;
    }

    /// Whether the selector's first match in the reactor is the module.
    private static boolean firstIs(final String selector, final Path base, final List<Project> reactor,
                                   final Project module) {
        Optional<Project> first = reactor.stream().filter(project -> matches(selector, base, project)).findFirst();
        return first.isPresent() && first.get().basedir().equals(module.basedir());
    }

    /// A selector without the `?` that makes it optional.
    private static String optional(final String selector) {
        String stripped = selector.strip();
        return stripped.startsWith("?") ? stripped.substring(1) : stripped;
    }

    private static boolean matches(final String selector, final Path base, final Project project) {
        int colon = selector.indexOf(':');
        if (colon >= 0) {
            String group = selector.substring(0, colon);
            return (group.isEmpty() || group.equals(project.groupId()))
                && selector.substring(colon + 1).equals(project.artifactId());
        }
        Path selected = base.resolve(selector).normalize();
        return same(selected, project.basedir()) || same(selected, project.pom());
    }

    /// A project of the reactor, as a selector matches it.
    ///
    /// @param basedir its directory
    /// @param pom its POM file
    record Project(String groupId, String artifactId, Path basedir, Path pom) {
    }

    private static boolean same(final Path a, final Path b) {
        try {
            return (Files.exists(a) && Files.exists(b)) ? Files.isSameFile(a, b) : a.equals(b.normalize());
        } catch (final IOException e) {
            return a.equals(b.normalize());
        }
    }
}
