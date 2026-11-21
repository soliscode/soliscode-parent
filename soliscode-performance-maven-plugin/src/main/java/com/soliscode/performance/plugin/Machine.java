/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleSupplier;

/// What a run reads of the machine it runs on, and the clocks it keeps (design.md, sections 8.2 and 12.4): the host
/// its factors and power are read from, the load average before measuring, the quiet wait's clock, the real clocks
/// the sleep check compares, and what keeps the machine awake. The real machine is this one; the tests' are
/// simulated.
///
/// @param host the host's commands and files
/// @param loadAverage the system's load average, negative where it cannot be read
/// @param clocks the real clocks: the wall clock and the monotonic one
/// @param awake what keeps the machine awake while the gate measures
/// @param waitClock the quiet wait's clock where no fixture makes it simulated
record Machine(HostSource host, DoubleSupplier loadAverage, Clocks clocks, Awake awake, WaitClock waitClock) {

    /// The gap between the wall clock's and the monotonic clock's elapsed time over a launch past which the machine
    /// slept.
    static final Duration SLEPT = Duration.ofSeconds(5);

    /// The real machine.
    static Machine real() {
        HostSource host = HostSource.real();
        return new Machine(host, () -> ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage(),
            Clocks.REAL, Awake.real(host), WaitClock.real());
    }

    /// The real clocks: the wall clock, in milliseconds since the epoch, and the monotonic one, in nanoseconds, which
    /// stops while the machine sleeps (`mach_absolute_time` on macOS, `CLOCK_MONOTONIC` on Linux).
    interface Clocks {

        /// The JVM's own clocks.
        Clocks REAL = new Clocks() {
            @Override
            public long wallMillis() {
                return System.currentTimeMillis();
            }

            @Override
            public long nanoTime() {
                return System.nanoTime();
            }
        };

        /// Returns the wall clock.
        long wallMillis();

        /// Returns the monotonic clock.
        long nanoTime();
    }

    /// The quiet wait's clock: its time and its sleep, real or simulated (design.md, section 12.4).
    interface WaitClock {

        /// Returns the time, in milliseconds.
        long millis();

        /// Sleeps.
        void sleep(Duration duration) throws InterruptedException;

        /// The real clock.
        static WaitClock real() {
            return new WaitClock() {
                @Override
                public long millis() {
                    return System.currentTimeMillis();
                }

                @Override
                public void sleep(final Duration duration) throws InterruptedException {
                    Thread.sleep(duration);
                }
            };
        }

        /// A simulated clock, whose sleep advances it at once.
        static WaitClock simulated() {
            return new WaitClock() {
                private long now;

                @Override
                public long millis() {
                    return now;
                }

                @Override
                public void sleep(final Duration duration) {
                    now += duration.toMillis();
                }
            };
        }
    }

    /// Keeps the machine awake: on macOS `caffeinate -i -w` on Maven's pid, from the quiet wait to the last launch;
    /// on Linux each launch's command under `systemd-inhibit`, where a probe of it succeeds (design.md, section 12.4).
    interface Awake {

        /// Nothing keeps the machine awake.
        Awake NONE = new Awake() {
            @Override
            public Keeping start() {
                return new Keeping(false, Optional.empty());
            }

            @Override
            public List<String> prefix(final String module) {
                return List.of();
            }
        };

        /// Starts keeping the machine awake, if this OS has a way; the result stops it when closed, and says
        /// whether it is in place.
        Keeping start();

        /// Returns what a launch's command is run under: `systemd-inhibit`'s arguments where it is in place, or none.
        List<String> prefix(String module);


        /// The real one for this host's OS.
        static Awake real(final HostSource host) {
            return new Awake() {
                private Optional<Boolean> inhibit = Optional.empty();

                @Override
                public Keeping start() {
                    if ("macos".equals(host.os())) {
                        try {
                            Process caffeinate = new ProcessBuilder("caffeinate", "-i", "-w",
                                String.valueOf(ProcessHandle.current().pid()))
                                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                            return new Keeping(caffeinate.isAlive(), Optional.of(caffeinate));
                        } catch (final IOException e) {
                            return new Keeping(false, Optional.empty());
                        }
                    }
                    return new Keeping(!prefix("probe").isEmpty(), Optional.empty());
                }

                @Override
                public List<String> prefix(final String module) {
                    if (!"linux".equals(host.os())) {
                        return List.of();
                    }
                    if (inhibit.isEmpty()) {
                        inhibit = Optional.of(host.succeeded(probe().toArray(String[]::new))
                            .isPresent());
                    }
                    return inhibit.get() ? inhibit(module) : List.of();
                }
            };
        }

        /// `systemd-inhibit`'s arguments, before the command it runs.
        static List<String> inhibit(final String module) {
            return List.of("systemd-inhibit", "--what=sleep", "--who=soliscode-performance",
                "--why=a performance run of " + module, "--mode=block");
        }

        /// The probe of `systemd-inhibit`: it run around `true`.
        static List<String> probe() {
            List<String> probe = new java.util.ArrayList<>(inhibit("probe"));
            probe.add("true");
            return probe;
        }
    }

    /// The machine kept awake, or not, until closed.
    ///
    /// @param inPlace whether something keeps the machine awake
    /// @param process the process that does, which closing ends
    record Keeping(boolean inPlace, Optional<Process> process) implements AutoCloseable {

        @Override
        public void close() {
            process.ifPresent(Process::destroy);
        }
    }
}
