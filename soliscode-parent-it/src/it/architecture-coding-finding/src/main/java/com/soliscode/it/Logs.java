/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.util.logging.Logger;

/** Logs through java.util.logging. */
public class Logs {

    private static final Logger LOG = Logger.getLogger(Logs.class.getName());

    /**
     * Logs a line.
     *
     * @param line the line
     */
    public void log(final String line) {
        LOG.info(line);
    }
}
