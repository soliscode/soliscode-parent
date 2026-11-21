/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.assertj.core.api.Assertions;

/** Main code that uses AssertJ. */
public class UsesAssertJ {

    /**
     * Checks a value.
     *
     * @param value the value
     */
    public void check(final String value) {
        Assertions.assertThat(value).isNotEmpty();
    }
}
