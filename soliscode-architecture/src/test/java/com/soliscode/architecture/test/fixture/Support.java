/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.test.fixture;

import org.junit.jupiter.api.Assertions;

/** Test support in a test package: it may use JUnit. */
public class Support {

    /**
     * Checks a value.
     *
     * @param value the value
     */
    public void check(final String value) {
        Assertions.assertNotNull(value);
    }
}
