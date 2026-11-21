/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.injection.bad;

import jakarta.inject.Inject;

/** Has a field injected. */
public class Injected {

    @Inject
    private String name = "";

    /**
     * The field.
     *
     * @return the name
     */
    public String name() {
        return name;
    }
}
