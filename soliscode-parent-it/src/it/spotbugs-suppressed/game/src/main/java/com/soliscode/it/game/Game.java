/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.game;

import com.soliscode.it.dice.Dice;

/** Game. */
public final class Game {
    private Game() { }

    /**
     * Answers.
     *
     * @return the answer
     */
    public static int play() {
        return Dice.roll();
    }
}
