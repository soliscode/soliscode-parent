/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.logging.bad;

import java.util.logging.Logger;

/** Logs through java.util.logging. */
public class Logs {

    /**
     * Logs a line.
     *
     * @param line the line
     */
    public void log(final String line) {
        Logger.getLogger(Logs.class.getName()).info(line);
    }
}
