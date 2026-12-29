/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.util.Random;

/** Dice. */
public final class Dice {
    private Dice() { }

    /**
     * Answers.
     *
     * @return the answer
     */
    public static int roll() {
        return new Random().nextInt(6);
    }
}
