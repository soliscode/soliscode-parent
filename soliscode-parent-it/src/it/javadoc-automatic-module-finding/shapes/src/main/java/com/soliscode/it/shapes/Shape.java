/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.shapes;

/// A shape that can be copied.
public interface Shape {

    /// Returns a copy of this shape.
    ///
    /// @return a new shape equal to this one
    Shape copy();

    /// Returns the name of this kind of shape.
    ///
    /// @return the name, in lower case
    default String name() {
        return "shape";
    }
}
