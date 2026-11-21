/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.testcode.good;

import java.util.List;

/** Main code that uses the JDK alone. */
public class UsesJdk {

    /**
     * A list.
     *
     * @return an empty list
     */
    public List<String> none() {
        return List.of();
    }
}
