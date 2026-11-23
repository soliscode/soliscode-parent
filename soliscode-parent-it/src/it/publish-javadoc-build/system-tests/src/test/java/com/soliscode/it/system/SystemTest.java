/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.system;

import org.junit.jupiter.api.Test;

import com.soliscode.it.core.Words;

import static org.junit.jupiter.api.Assertions.fail;

class SystemTest {

    @Test
    void neverRunsInThePublishBuild() {
        fail("publish-javadoc.sh's build ran a system test (" + Words.upper("system") + ")");
    }
}
