/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.testcode.bad;

import com.soliscode.architecture.fixture.clean.Clean;

/** Main code that uses a test class: every fixture is compiled from test sources. */
public class UsesTestClass {

    /**
     * A test class.
     *
     * @return a new {@link Clean}
     */
    public Clean clean() {
        return new Clean("x");
    }
}
