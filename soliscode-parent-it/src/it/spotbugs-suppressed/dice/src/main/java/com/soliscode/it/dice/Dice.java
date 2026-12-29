/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.dice;

import java.util.Random;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/** Dice. */
public final class Dice {
    private Dice() { }

    /**
     * Answers.
     *
     * @return the answer
     */
    @SuppressFBWarnings(value = {"DMI_RANDOM_USED_ONLY_ONCE", "PREDICTABLE_RANDOM"},
        justification = "One roll, and no secret")
    public static int roll() {
        return new Random().nextInt(6);
    }
}
