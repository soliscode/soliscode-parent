/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

class AddedTest {

    @Test
    void twiceRuns() {
        new Added().twice(3);
    }
}
