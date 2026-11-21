/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/// Reads the machine's power at a launch's start, every 60 s while the plugin waits for it, and at its end, on the
/// real clocks, in a daemon thread of the plugin's JVM (design.md, sections 8.2 and 12.4).
final class PowerPoll implements AutoCloseable {

    /// How often the power is read during a launch.
    static final Duration EVERY = Duration.ofSeconds(60);

    /// No poll: the machine fixture gives the power.
    static final PowerPoll NONE = new PowerPoll(Optional.empty(), Optional.empty(), new CountDownLatch(0));

    private final Optional<Thread> thread;
    private final Optional<Runnable> last;
    private final CountDownLatch stop;

    private PowerPoll(final Optional<Thread> polling, final Optional<Runnable> end, final CountDownLatch stopped) {
        this.thread = polling;
        this.last = end;
        this.stop = stopped;
    }

    /// Reads the power now, and starts reading it every [#EVERY].
    static PowerPoll start(final Machine machine, final Consumer<PowerReading> readings) {
        return start(machine, readings, EVERY);
    }

    static PowerPoll start(final Machine machine, final Consumer<PowerReading> readings, final Duration every) {
        Runnable read = () -> readings.accept(PowerReading.read(machine.host(),
            Instant.ofEpochMilli(machine.clocks().wallMillis())));
        read.run();
        CountDownLatch stop = new CountDownLatch(1);
        // stopped by the latch, never by an interrupt, which would make a reading in progress read nothing
        Thread polling = new Thread(() -> {
            try {
                while (!stop.await(every.toMillis(), TimeUnit.MILLISECONDS)) {
                    read.run();
                }
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "soliscode-performance-power");
        polling.setDaemon(true);
        polling.start();
        return new PowerPoll(Optional.of(polling), Optional.of(read), stop);
    }

    /// Stops reading, and reads the power once more, at the launch's end.
    @Override
    public void close() {
        stop.countDown();
        thread.ifPresent(polling -> {
            try {
                polling.join();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        last.ifPresent(Runnable::run);
    }
}
