/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.circles;

/// A circle.
public final class Circle {

    private final int radius;

    /// Creates a circle.
    ///
    /// @param length the radius
    public Circle(final int length) {
        this.radius = length;
    }

    /// {@inheritDoc}
    @Override
    public String toString() {
        return "circle of " + radius;
    }
}
