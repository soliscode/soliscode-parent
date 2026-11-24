/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FixturesTest {

    @Test
    void wordIsTheFixturesWord() {
        assertEquals("fixture", Fixtures.word());
    }
}
