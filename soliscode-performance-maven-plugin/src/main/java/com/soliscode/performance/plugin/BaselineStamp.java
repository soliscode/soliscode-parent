/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/// The `baseline` goal's stamp of a run: the blob of each baseline file it wrote from that run, by the file's path from
/// the working copy's top, `<git common dir>/soliscode/performance/stamps/<module path>/<run id>.json`. The release
/// check's step 5 keeps a record whose commit differs from `HEAD` only by baselines its run's stamp holds as they are
/// at `HEAD` (design.md, section 12.8).
///
/// @param run the run's id
/// @param blobs each baseline file's blob id, the blob git would stage for the file at its path, by that path from
///              the top
record BaselineStamp(String run, Map<String, String> blobs) {

    /// The stamps' directory under the git common directory, beside the records'.
    static final Path STAMPS = Path.of("soliscode", "performance", "stamps");

    private static final int FORMAT = 1;

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    BaselineStamp {
        blobs = Collections.unmodifiableSortedMap(new TreeMap<>(blobs));
    }

    /// The stamp of the run in the module's stamps directory; empty where there is none.
    static Optional<BaselineStamp> read(final Path directory, final String run) throws GateException {
        Path file = directory.resolve(run + RunRecord.SUFFIX);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            JsonNode json = JSON.readTree(Files.readString(file));
            JsonNode blobs = json == null ? null : json.get("blobs");
            if (json == null || blobs == null || !blobs.isObject() || json.path("format").asInt() != FORMAT
                || !run.equals(json.path("run").asText())) {
                throw new GateException("the baseline stamp " + file + " is not a stamp of format " + FORMAT
                    + " of the run " + run);
            }
            Map<String, String> read = new TreeMap<>();
            blobs.properties().forEach(entry -> read.put(entry.getKey(), entry.getValue().asText()));
            return Optional.of(new BaselineStamp(run, read));
        } catch (final IOException e) {
            throw new GateException("the baseline stamp " + file + " cannot be read: " + e.getMessage());
        }
    }

    /// Stamps the baseline file the goal just wrote from the run, in the module's stamps directory, keeping the other
    /// files of the run's stamp; returns the stamp's file, or empty outside a git working copy.
    static Optional<Path> stamp(final Path module, final String run, final Path baseline) throws GateException {
        Optional<RunRecord.Place> place = RunRecord.place(module, STAMPS);
        String relative = module.relativize(baseline.toAbsolutePath()).toString().replace('\\', '/');
        // the blob git would stage for the file at its path: --path, which git takes from the module's directory as
        // it takes the file's own name, applies that path's attributes (a clean filter, text and eol), as git add does
        Optional<String> blob = Git.run(module, "hash-object", "--path=" + relative, "--",
            baseline.toAbsolutePath().toString()).map(String::strip);
        if (place.isEmpty() || blob.isEmpty()) {
            return Optional.empty();
        }
        String path = (".".equals(place.get().path()) ? "" : place.get().path() + "/") + relative;
        Map<String, String> blobs = new TreeMap<>(read(place.get().directory(), run).map(BaselineStamp::blobs)
            .orElse(Map.of()));
        blobs.put(path, blob.get());
        try {
            return Optional.of(new BaselineStamp(run, blobs).write(place.get().directory()));
        } catch (final IOException e) {
            throw new GateException("the baseline stamp of the run " + run + " cannot be written: " + e.getMessage());
        }
    }

    /// Writes the stamp through a temporary file moved into place, as a record is written.
    private Path write(final Path directory) throws IOException {
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, run + "-", ".tmp");
        try {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("format", FORMAT);
            json.put("run", run);
            json.put("blobs", blobs);
            Files.writeString(temporary, JSON.writeValueAsString(json) + "\n");
            Path file = directory.resolve(run + RunRecord.SUFFIX);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return file;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
