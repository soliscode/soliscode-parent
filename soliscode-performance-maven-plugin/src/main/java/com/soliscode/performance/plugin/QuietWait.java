/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import com.soliscode.performance.plugin.fixture.MachineReading;

/// Waits before measuring for a quiet machine: reads it every 30 s, at most 30 minutes (D-9), on the wait's own clock,
/// and measures anyway if it stays noisy, so the run is then not checked but its allocation bounds are (design.md,
/// sections 8.2 and 12.4). A reading whose load cannot be read, or whose only fault is power that cannot be read,
/// ends the wait at once, since waiting cannot change it.
final class QuietWait {

    /// How often the machine is read.
    static final Duration EVERY = Duration.ofSeconds(30);

    /// How long it is waited for.
    static final Duration LIMIT = Duration.ofMinutes(30);

    private static final long MINUTE = Duration.ofMinutes(1).toMillis();

    private QuietWait() {
    }

    /// Waits, and returns the last reading with the power read with it, and how the wait went.
    static Waited run(final Supplier<Read> machine, final Machine.WaitClock clock, final LogSink log,
                      final String prefix) {
        long start = clock.millis();
        List<PowerReading> power = new ArrayList<>();
        long logged = -1;
        while (true) {
            Read read = machine.get();
            read.power().ifPresent(power::add);
            MachineReading reading = read.reading();
            long waited = clock.millis() - start;
            if (!reading.measured() || !reading.noisy()) {
                String reason = reading.measured() ? "quiet" : "load not measured";
                if (reading.measured() && read.power().map(now -> !now.unread().isEmpty()).orElse(false)) {
                    reason = "power not read";
                    log.warn(prefix + "the machine's " + read.power().get().unread() + " cannot be read, so the "
                        + "run is not checked (power not read); waiting cannot change it, so it is measured now");
                }
                return new Waited(reading, power, new Result(waited / 1000, "quiet".equals(reason), reason));
            }
            if (waited >= LIMIT.toMillis()) {
                log.warn(prefix + "the machine stayed noisy for " + LIMIT.toMinutes() + " minutes (" + describe(reading)
                    + "), so it is measured anyway, and the run is not checked");
                return new Waited(reading, power, new Result(waited / 1000, false, "stayed noisy"));
            }
            if (waited / MINUTE != logged) {
                logged = waited / MINUTE;
                log.info(prefix + "waiting for a quiet machine (" + describe(reading) + "), " + logged + " of "
                    + LIMIT.toMinutes() + " minutes");
            }
            try {
                clock.sleep(EVERY);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Waited(reading, power, new Result(waited / 1000, false, "interrupted"));
            }
        }
    }

    /// A reading as the log writes it.
    static String describe(final MachineReading reading) {
        List<String> parts = new ArrayList<>();
        parts.add("load " + Report.number(reading.load()) + " of " + reading.logicalCores() + " cores, a quarter "
            + Report.number(reading.logicalCores() / 4.0));
        if (reading.onBattery()) {
            parts.add("on battery");
        }
        if (reading.lowPower()) {
            parts.add("in low-power mode");
        }
        return String.join(", ", parts);
    }

    /// One read of the machine: the reading, and the power read with it, if it was.
    ///
    /// @param reading the reading
    /// @param power the power, which the fixture does not give
    record Read(MachineReading reading, Optional<PowerReading> power) {
    }

    /// What the wait leaves: its last reading, the power it read, and how it went.
    ///
    /// @param before the last reading, the run's `before`
    /// @param power every power reading
    /// @param result how it went
    record Waited(MachineReading before, List<PowerReading> power, Result result) {

        Waited {
            power = List.copyOf(power);
        }
    }

    /// How the wait went.
    ///
    /// @param seconds how long it waited, on its clock
    /// @param quiet whether the machine was quiet at its end
    /// @param reason `quiet`, `stayed noisy`, `load not measured`, `power not read` or `interrupted`
    record Result(long seconds, boolean quiet, String reason) {
    }
}
