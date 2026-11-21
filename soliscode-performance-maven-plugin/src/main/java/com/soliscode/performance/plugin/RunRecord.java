/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/// A run's record, which the release check reads: `<git common dir>/soliscode/performance/runs/<prefix><run id>.json`,
/// the prefix being the module's path from the working copy's top (design.md, sections 9.1 and 12.5). The one place
/// records are written, read and placed, for both goals.
///
/// @param id the run's id
/// @param start its start
/// @param end its end
/// @param path the module's path from the working copy's top, `.` at the top
/// @param hostKey the host key's readable name
/// @param factors the host key's factors
/// @param filtered whether an include was given
/// @param overrides the names of the JMH overrides given
/// @param outcome `PASSED`, `FAILED`, `NOT CHECKED` or, for a run that has not finished, `NOT FINISHED`
/// @param comparedForEveryMetric whether the run passed, full, compared with a baseline for every case and metric
/// @param plugin the plugin's version
/// @param commit `HEAD`'s commit when it ran
/// @param clean whether the tree was clean
/// @param tree the working copy's tree hash, or empty
/// @param fixtures the fixtures it read
/// @param pom the file name of the module's POM the run was built with, so that a record of one POM never stands for a
///            build of another in the same directory
record RunRecord(String id, Instant start, Instant end, String path, String hostKey, Map<String, String> factors,
                 boolean filtered, List<String> overrides, String outcome, boolean comparedForEveryMetric,
                 String plugin, String commit, boolean clean, Optional<String> tree, List<String> fixtures,
                 String pom) {

    /// The records' directory under the git common directory.
    static final Path RUNS = Path.of("soliscode", "performance", "runs");

    /// The ending of a record's file name.
    static final String SUFFIX = ".json";

    private static final int FORMAT = 1;

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    RunRecord {
        factors = Collections.unmodifiableSortedMap(new TreeMap<>(factors));
        overrides = List.copyOf(overrides);
        fixtures = List.copyOf(fixtures);
    }

    /// A record of a module whose POM is `pom.xml`.
    RunRecord(final String runId, final Instant started, final Instant ended, final String modulePath,
              final String key, final Map<String, String> keyFactors, final boolean wasFiltered,
              final List<String> overridden, final String result, final boolean everyMetric, final String version,
              final String head, final boolean wasClean, final Optional<String> treeHash,
              final List<String> fixturesRead) {
        this(runId, started, ended, modulePath, key, keyFactors, wasFiltered, overridden, result, everyMetric, version,
            head, wasClean, treeHash, fixturesRead, "pom.xml");
    }

    /// The record of a run that reached an outcome, of the module's POM; empty outside a git working copy.
    static Optional<RunRecord> of(final RunSummary run, final String path, final String pom) {
        return run.tree().commit().map(commit -> new RunRecord(run.id(), run.start(), run.end(), path,
            run.host().readableName(), run.host().factors(), run.include().isPresent(),
            List.copyOf(new TreeMap<>(run.overrides()).keySet()), run.outcome().value(),
            run.outcome().comparedForEveryMetric(), run.plugin(), commit, run.tree().clean(), run.tree().tree(),
            run.fixtures(), pom));
    }

    /// Whether the run was full, as the release check counts it: no include and no overrides (R-62).
    boolean full() {
        return !filtered && overrides.isEmpty();
    }

    /// Whether the record is of this host: its key's readable name and its factors are both the key's.
    boolean matches(final HostKey key) {
        return hostKey.equals(key.readableName()) && factors.equals(key.factors());
    }

    boolean failed() {
        return Outcome.FAILED.equals(outcome);
    }

    /// Where a module's records are: the git common directory's `soliscode/performance/runs/` and the module's path
    /// from the working copy's top, as git computes it; empty outside a git working copy.
    static Optional<Place> place(final Path module) {
        return place(module, RUNS);
    }

    /// Where a module's files of a kind are: the git common directory's `under` and the module's path from the working
    /// copy's top; empty outside a git working copy. Records are under [#RUNS], the baseline goal's stamps under
    /// [BaselineStamp#STAMPS].
    static Optional<Place> place(final Path module, final Path under) {
        Optional<String> common = Git.run(module, "rev-parse", "--git-common-dir").map(String::strip);
        Optional<String> prefix = Git.run(module, "rev-parse", "--show-prefix").map(String::strip);
        if (common.isEmpty() || prefix.isEmpty()) {
            return Optional.empty();
        }
        // resolved against the module's directory where git prints it relative (git before 2.31 has no
        // --path-format)
        Path runs = module.resolve(common.get()).normalize().resolve(under);
        String path = prefix.get().isEmpty() ? "." : prefix.get().substring(0, prefix.get().length() - 1);
        return Optional.of(new Place(prefix.get().isEmpty() ? runs : runs.resolve(path), path));
    }

    /// Writes the record into its directory, through a temporary file moved into place, so that a reader never sees
    /// half of one, and returns its file.
    Path write(final Path directory) throws IOException {
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, id + "-", ".tmp");
        try {
            Files.writeString(temporary, JSON.writeValueAsString(json()) + "\n");
            Path file = directory.resolve(id + SUFFIX);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return file;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /// Reads a module's records, the regular `*.json` files directly in its directory, oldest first (by start, then
    /// id); a file that is not a record fails, naming it.
    static List<RunRecord> read(final Path directory) throws GateException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<RunRecord> records = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file : files.filter(Files::isRegularFile)
                .filter(file -> file.getFileName().toString().endsWith(SUFFIX)).sorted().toList()) {
                records.add(parse(file));
            }
        } catch (final IOException e) {
            throw new GateException("the run records in " + directory + " cannot be read: " + e);
        }
        records.sort(Comparator.comparing(RunRecord::start).thenComparing(RunRecord::id));
        return records;
    }

    private static RunRecord parse(final Path file) throws GateException {
        try {
            JsonNode json = JSON.readTree(Files.readString(file));
            if (json == null || json.path("format").asInt() != FORMAT) {
                throw new GateException("the run record " + file + " is not a record of format " + FORMAT);
            }
            Map<String, String> factors = factors(json, file);
            return new RunRecord(text(json, "id", file), Instant.parse(text(json, "start", file)),
                Instant.parse(text(json, "end", file)), text(json, "path", file), text(json, "hostKey", file),
                factors, bool(json, "filtered", file), strings(json, "overrides", file), text(json, "outcome", file),
                bool(json, "comparedForEveryMetric", file), text(json, "plugin", file), text(json, "commit", file),
                bool(json, "clean", file), Optional.ofNullable(json.get("tree")).filter(JsonNode::isTextual)
                    .map(JsonNode::asText), strings(json, "fixtures", file), text(json, "pom", file));
        } catch (final IOException | DateTimeParseException e) {
            throw new GateException("the run record " + file + " cannot be read: " + e.getMessage());
        }
    }

    /// The record's factors, an object of strings: a record without them would match no key, and so never void.
    private static Map<String, String> factors(final JsonNode json, final Path file) throws GateException {
        JsonNode value = json.get("factors");
        if (value == null || !value.isObject() || value.isEmpty()) {
            throw missing("factors", file);
        }
        Map<String, String> factors = new TreeMap<>();
        for (final Map.Entry<String, JsonNode> entry : value.properties()) {
            if (!entry.getValue().isTextual()) {
                throw missing("factors", file);
            }
            factors.put(entry.getKey(), entry.getValue().asText());
        }
        return factors;
    }

    private static String text(final JsonNode json, final String field, final Path file) throws GateException {
        JsonNode value = json.get(field);
        if (value == null || !value.isTextual()) {
            throw missing(field, file);
        }
        return value.asText();
    }

    private static boolean bool(final JsonNode json, final String field, final Path file) throws GateException {
        JsonNode value = json.get(field);
        if (value == null || !value.isBoolean()) {
            throw missing(field, file);
        }
        return value.asBoolean();
    }

    private static List<String> strings(final JsonNode json, final String field, final Path file)
        throws GateException {
        JsonNode value = json.get(field);
        if (value == null || !value.isArray()) {
            throw missing(field, file);
        }
        List<String> strings = new ArrayList<>();
        value.forEach(element -> strings.add(element.asText()));
        return strings;
    }

    private static GateException missing(final String field, final Path file) {
        return new GateException("the run record " + file + " has no " + field + " of its type");
    }

    private Map<String, Object> json() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("format", FORMAT);
        json.put("id", id);
        json.put("start", start.toString());
        json.put("end", end.toString());
        json.put("path", path);
        json.put("hostKey", hostKey);
        json.put("factors", factors);
        json.put("filtered", filtered);
        json.put("overrides", overrides);
        json.put("outcome", outcome);
        json.put("comparedForEveryMetric", comparedForEveryMetric);
        json.put("plugin", plugin);
        json.put("commit", commit);
        json.put("clean", clean);
        json.put("tree", tree.orElse(null));
        json.put("fixtures", fixtures);
        json.put("pom", pom);
        return json;
    }

    /// Where a module's records go: their directory, and the module's path from the working copy's top.
    ///
    /// @param directory the records' directory
    /// @param path the module's path from the top, `.` at the top
    record Place(Path directory, String path) {
    }
}
