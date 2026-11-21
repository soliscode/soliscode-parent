/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.clean;

import java.time.LocalDate;

/** Keeps every general coding rule: a field without injection, java.time, a specific exception. */
public class Clean {

    private final String name;

    /**
     * Makes one.
     *
     * @param label a name
     */
    public Clean(final String label) {
        this.name = label;
    }

    /**
     * Today, or a refusal.
     *
     * @return today
     */
    public LocalDate today() {
        if (name.isEmpty()) {
            throw new IllegalStateException("no name");
        }
        return LocalDate.now();
    }
}
