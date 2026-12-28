/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.squares;

import com.soliscode.it.shapes.Shape;

/// A square, built by its builder.
public final class Square implements Shape {

    private final int side;

    private Square(final int length) {
        this.side = length;
    }

    /// Returns a builder of squares.
    ///
    /// @return a builder whose side is 1
    public static Builder builder() {
        return new Builder();
    }

    /// {@inheritDoc}
    @Override
    public Square copy() {
        return new Square(side);
    }

    /// {@inheritDoc}
    @Override
    public String name() {
        return "square of " + side;
    }

    /// Builds a square, and copies the builder in the same way as the shape it builds.
    public static final class Builder implements Shape {

        private int side = 1;

        private Builder() {
        }

        /// Sets the side.
        ///
        /// @param value the length of a side
        /// @return this builder
        public Builder side(final int value) {
            this.side = value;
            return this;
        }

        /// Returns the square.
        ///
        /// @return a square of this builder's side
        public Square build() {
            return new Square(side);
        }

        /// {@inheritDoc}
        @Override
        public Builder copy() {
            return new Builder().side(side);
        }

        /// {@inheritDoc}
        @Override
        public String name() {
            return "builder of squares";
        }
    }
}
