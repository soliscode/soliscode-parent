/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

class WordsTest {

    @Test
    void neverRunsInThePublishBuild() {
        fail("publish-javadoc.sh's build ran a unit test (" + Words.upper("core") + ")");
    }
}
