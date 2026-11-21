/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.exceptions.bad;

/** Throws a generic exception. */
public class Thrower {

    /** Always throws. */
    public void fail() {
        throw new RuntimeException("generic");
    }
}
