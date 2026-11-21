/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.testcode.bad;

import org.assertj.core.api.Assertions;
import org.mockito.Mockito;

/** Main code that uses AssertJ, JUnit and Mockito. */
public class UsesFrameworks {

    /**
     * Checks a value three ways.
     *
     * @param value the value
     */
    public void check(final String value) {
        Assertions.assertThat(value).isNotNull();
        org.junit.jupiter.api.Assertions.assertNotNull(value);
        Mockito.mock(value);
    }
}
