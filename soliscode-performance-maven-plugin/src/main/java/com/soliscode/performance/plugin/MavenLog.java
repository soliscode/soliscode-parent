/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import org.apache.maven.plugin.logging.Log;

/// A run's log lines in Maven's log.
final class MavenLog implements LogSink {

    private final Log log;

    MavenLog(final Log mavenLog) {
        this.log = mavenLog;
    }

    @Override
    public void info(final String line) {
        log.info(line);
    }

    @Override
    public void warn(final String line) {
        log.warn(line);
    }
}
