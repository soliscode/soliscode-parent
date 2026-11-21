/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.Serial;

/// A run that failed while measuring: a benchmark or a scenario failed, or its output could not be written.
final class MeasurementException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    MeasurementException(final String message) {
        super(message);
    }

    MeasurementException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
