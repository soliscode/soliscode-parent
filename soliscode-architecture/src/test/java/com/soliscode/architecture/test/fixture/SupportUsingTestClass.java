/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.test.fixture;

import com.soliscode.architecture.fixture.clean.Clean;

/** Test support in a test package that uses a test class: still refused. */
public class SupportUsingTestClass {

    /**
     * A test class.
     *
     * @return a new {@link Clean}
     */
    public Clean clean() {
        return new Clean("x");
    }
}
