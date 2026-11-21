/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.Serial;

/// A run refused for its configuration, before anything was measured: the message names the case or setting.
final class ConfigurationException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    ConfigurationException(final String message) {
        super(message);
    }
}
