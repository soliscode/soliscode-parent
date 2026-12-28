/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterModuleTest {

    @Test
    void greeterIsInItsModule() {
        assertEquals("com.soliscode.it", Greeter.class.getModule().getName());
    }
}
