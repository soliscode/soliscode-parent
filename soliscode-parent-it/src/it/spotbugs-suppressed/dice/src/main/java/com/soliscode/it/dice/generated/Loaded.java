/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.dice.generated;

import java.util.Random;

/** Loaded. */
public final class Loaded {
    private Loaded() { }

    /**
     * Answers.
     *
     * @return the answer
     */
    public static int roll() {
        return new Random().nextInt(6);
    }
}
