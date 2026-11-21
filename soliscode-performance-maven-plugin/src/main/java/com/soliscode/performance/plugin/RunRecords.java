/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/// A run's records: the pending one, written as soon as the run has its key, and the run's own, which replaces it
/// under the same id, in one move (design.md, section 12.5). A run that ends before its own is written leaves the
/// pending one, or a `FAILED` one, so that an earlier record of the module is voided as by a failed run. Outside a git
/// working copy there are none.
final class RunRecords {

    /// The outcome of a run that has not finished, or could not write its own record.
    static final String NOT_FINISHED = "NOT FINISHED";

    private static final DateTimeFormatter ID = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
        .withZone(ZoneOffset.UTC);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Module module;
    private final PerformanceProperties properties;
    private final LogSink log;
    private final String prefix;
    private final Optional<RunRecord.Place> place;
    private Optional<RunRecord> pending = Optional.empty();
    private Optional<HostKey> key = Optional.empty();

    RunRecords(final Module target, final PerformanceProperties runProperties, final LogSink sink,
               final String logPrefix) {
        this.module = target;
        this.properties = runProperties;
        this.log = sink;
        this.prefix = logPrefix;
        this.place = RunRecord.place(target.basedir());
    }

    /// A run's id: its start in UTC and a random suffix.
    private static String id(final Instant start, final SecureRandom random) {
        return ID.format(start) + "-" + HexFormat.of().toHexDigits((short) random.nextInt());
    }

    /// Writes the pending record, the first time the run has its key; later keys only replace the one a failure is
    /// recorded under. A pending record that cannot be written fails the run, before it measures anything more.
    void begin(final HostKey host) throws RunFailureException {
        key = Optional.of(host);
        if (pending.isPresent() || place.isEmpty()) {
            return;
        }
        if (Git.run(module.basedir(), "rev-parse", "--verify", "-q", "HEAD").isEmpty()) {
            // a working copy with no commit yet has nothing a record could be checked against
            return;
        }
        TreeState tree = TreeState.of(module.basedir());
        if (tree.commit().isEmpty() || tree.tree().isEmpty()) {
            throw new RunFailureException(prefix + "the working copy's state cannot be read (its tree hash could "
                + "not be computed), so no pending run record can be written: nothing is measured");
        }
        Instant now = Instant.now();
        RunRecord record = record(id(now, RANDOM), now, now, host, NOT_FINISHED, false, tree);
        write(record);
        pending = Optional.of(record);
    }

    /// The run's id: its pending record's, so that its own record replaces that one; else one from its start.
    String id(final Instant start) {
        return pending.map(RunRecord::id).orElseGet(() -> id(start, RANDOM));
    }

    /// Fails a run whose working copy changed between its pending record and its first launch (a checkout or a commit
    /// in the quiet wait): its classes were built before, so they would not be the code its record names.
    void unchangedSince(final TreeState now) throws RunFailureException {
        if (pending.isPresent() && (!now.commit().equals(Optional.of(pending.get().commit()))
            || now.clean() != pending.get().clean())) {
            throw new RunFailureException(prefix + "the working copy changed while the run waited for a quiet "
                + "machine (its commit, or whether it is clean), so the classes built before are not its code: run "
                + "again on a tree left alone");
        }
    }

    /// Writes the run's own record in its pending one's place; outside git, says there is none.
    void finish(final RunSummary run) throws RunFailureException {
        Optional<RunRecord> record = place.flatMap(where -> RunRecord.of(run, where.path(), module.pom()));
        if (record.isEmpty()) {
            log.info(prefix + "no run record: " + module.name() + " is not in a git working copy");
            return;
        }
        // the pending record's start, so that finishing never moves the run after a run that began while it waited
        RunRecord own = record.get();
        RunRecord placed = pending.map(started -> new RunRecord(own.id(), started.start(), own.end(), own.path(),
            own.hostKey(), own.factors(), own.filtered(), own.overrides(), own.outcome(), own.comparedForEveryMetric(),
            own.plugin(), own.commit(), own.clean(), own.tree(), own.fixtures(), own.pom())).orElse(own);
        write(placed);
        pending = Optional.empty();
    }

    /// Records a run that ended on the runner's failure as `FAILED`, in its pending record's place, under its id; a
    /// run with no pending record has measured nothing and records nothing. A record that cannot be written is warned
    /// of, and the pending one stays, which voids as the failure would.
    void fail() {
        if (pending.isEmpty() || key.isEmpty()) {
            return;
        }
        RunRecord started = pending.get();
        RunRecord failed = record(started.id(), started.start(), Instant.now(), key.get(), Outcome.FAILED, false,
            new TreeState(Optional.of(started.commit()), started.clean(), started.tree()));
        try {
            write(failed);
            pending = Optional.empty();
        } catch (final RunFailureException e) {
            log.warn(String.valueOf(e.getMessage()) + "; the pending record " + started.id() + " stays, and counts "
                + "as a failed run");
        }
    }

    /// Deletes the pending record of a run that ended on a configuration error, which records nothing.
    void abandon() {
        try {
            removePending();
        } catch (final RunFailureException e) {
            log.warn(String.valueOf(e.getMessage()) + "; it counts as a failed run until a later full run");
        }
    }

    private RunRecord record(final String id, final Instant start, final Instant end, final HostKey host,
                             final String outcome, final boolean everyMetric, final TreeState tree) {
        return new RunRecord(id, start, end, place.orElseThrow().path(), host.readableName(), host.factors(),
            properties.include().isPresent(), List.copyOf(properties.overrides().keySet()), outcome, everyMetric,
            module.plugin(), tree.commit().orElseThrow(), tree.clean(), tree.tree(),
            List.copyOf(properties.fixtures().keySet()), module.pom());
    }

    private void write(final RunRecord record) throws RunFailureException {
        Path directory = place.orElseThrow().directory();
        try {
            Path file = record.write(directory);
            if (!NOT_FINISHED.equals(record.outcome())) {
                log.info(prefix + "run record " + file);
            }
        } catch (final IOException e) {
            throw new RunFailureException(prefix + "the run record cannot be written into " + directory + ": " + e,
                e);
        }
    }

    private void removePending() throws RunFailureException {
        if (pending.isEmpty()) {
            return;
        }
        Path file = place.orElseThrow().directory().resolve(pending.get().id() + RunRecord.SUFFIX);
        try {
            Files.deleteIfExists(file);
            pending = Optional.empty();
        } catch (final IOException e) {
            throw new RunFailureException(prefix + "the pending run record " + file + " cannot be deleted: " + e, e);
        }
    }
}
