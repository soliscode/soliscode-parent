/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.squares;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SquareTest {

    @Test
    void copiesKeepTheSide() {
        Square square = Square.builder().side(2).copy().build();
        assertEquals("square of 2", square.copy().name());
        assertEquals("builder of squares", Square.builder().name());
    }
}
