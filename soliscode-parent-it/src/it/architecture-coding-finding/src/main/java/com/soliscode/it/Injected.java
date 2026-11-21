/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import jakarta.inject.Inject;

/** Has a field injected. */
public class Injected {

    @Inject
    private String name;

    /**
     * The injected field.
     *
     * @return the name
     */
    public String name() {
        return name;
    }
}
