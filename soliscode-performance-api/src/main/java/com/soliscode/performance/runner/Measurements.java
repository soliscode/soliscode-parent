/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

/// What runs around each measurement the runner makes: a JMH fork's measurement phase, or one repeat of a scenario
/// point in its JVM. A gate run has [#NONE]; a comparison's launch its configuration's freeze schedule (design.md,
/// section 12.6).
interface Measurements {

    /// Runs each measurement as it is.
    Measurements NONE = () -> Open.NONE;

    /// Opens a measurement, now.
    ///
    /// @return what ends it
    Open open();

    /// Runs one measurement, opened before it and ended after it, whether it fails or not.
    ///
    /// @param measurement the measurement
    /// @throws MeasurementException if it, or what runs around it, fails
    default void measure(final Measurement measurement) throws MeasurementException {
        Open open = open();
        boolean ran = false;
        try {
            measurement.run();
            ran = true;
        } finally {
            if (!ran) {
                open.endQuietly();
            }
        }
        open.end();
    }

    /// An open measurement.
    interface Open {

        /// A measurement nothing runs around.
        Open NONE = () -> {
        };

        /// Ends the measurement, as it ends.
        ///
        /// @throws MeasurementException if what ran around it failed
        void end() throws MeasurementException;

        /// Ends the measurement, where its own failure is the one reported.
        default void endQuietly() {
            try {
                end();
            } catch (final MeasurementException e) {
                // the measurement's own failure is reported in its place
            }
        }
    }

    /// One measurement.
    @FunctionalInterface
    interface Measurement {

        /// Runs it.
        ///
        /// @throws MeasurementException if it fails
        void run() throws MeasurementException;
    }
}
