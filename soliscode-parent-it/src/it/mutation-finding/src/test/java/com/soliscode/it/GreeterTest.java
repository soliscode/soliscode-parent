/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

class GreeterTest {

    @Test
    void greetRuns() {
        new Greeter().greet("Ada");
    }
}
