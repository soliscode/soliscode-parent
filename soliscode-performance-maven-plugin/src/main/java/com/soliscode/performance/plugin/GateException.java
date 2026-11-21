/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.Serial;

/// A run the gate refuses: a configuration error, an unknown switch, or a module the gate cannot run on. The goal
/// fails the build with its message.
final class GateException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    GateException(final String message) {
        super(message);
    }
}
