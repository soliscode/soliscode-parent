/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.Serial;

/// A run that failed while measuring, or whose output could not be read.
final class RunFailureException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    RunFailureException(final String message) {
        super(message);
    }

    RunFailureException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
