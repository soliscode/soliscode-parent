/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GraderTest {

    @Test
    void gradeGivesTheTopTwoGradesAndTheLowest() {
        final Grader grader = new Grader();
        assertEquals("A", grader.grade(95));
        assertEquals("B", grader.grade(85));
        assertEquals("F", grader.grade(10));
    }
}
