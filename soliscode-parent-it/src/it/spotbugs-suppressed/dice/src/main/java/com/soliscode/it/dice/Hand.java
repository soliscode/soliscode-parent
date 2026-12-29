/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.dice;

/** Holds an array it neither copies in nor out, and refuses an empty one: the patterns the parent leaves out. */
public class Hand {
    private final int[] rolls;

    /**
     * Creates a hand.
     *
     * @param values the rolls, not empty
     */
    public Hand(final int[] values) {
        if (values.length == 0) {
            throw new IllegalArgumentException("no rolls");
        }
        rolls = values;
    }

    /**
     * Returns the rolls.
     *
     * @return the rolls
     */
    public int[] rolls() {
        return rolls;
    }
}
