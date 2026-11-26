/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.shapes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShapeTest {

    @Test
    void nameIsShapeByDefault() {
        Shape shape = new Shape() {
            @Override
            public Shape copy() {
                return this;
            }
        };
        assertEquals("shape", shape.name());
    }
}
