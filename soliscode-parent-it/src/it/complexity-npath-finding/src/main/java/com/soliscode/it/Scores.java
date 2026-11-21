/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Scores a number, in two ways.
public final class Scores {

    /// Creates the scorer.
    public Scores() {
        // nothing to set up
    }

    /// Scores a number by nine tests in a row: NPath 512, over the limit.
    ///
    /// @param value the number
    /// @return its score
    public int overLimit(final int value) {
        int score = 0;
        if (value > 0) {
            score++;
        }
        if (value > 1) {
            score++;
        }
        if (value > 2) {
            score++;
        }
        if (value > 3) {
            score++;
        }
        if (value > 4) {
            score++;
        }
        if (value > 5) {
            score++;
        }
        if (value > 6) {
            score++;
        }
        if (value > 7) {
            score++;
        }
        if (value > 8) {
            score++;
        }
        return score;
    }

    /// Scores a number by two tests and three chains of four: NPath 2 x 2 x 5 x 5 x 5 = 500, at the limit.
    ///
    /// @param value the number
    /// @return its score
    public int atLimit(final int value) {
        int score = 0;
        if (value > 0) {
            score++;
        }
        if (value > 1) {
            score++;
        }
        if (value == 10) {
            score += 1;
        } else if (value == 11) {
            score += 2;
        } else if (value == 12) {
            score += 3;
        } else if (value == 13) {
            score += 4;
        }
        if (value == 20) {
            score += 1;
        } else if (value == 21) {
            score += 2;
        } else if (value == 22) {
            score += 3;
        } else if (value == 23) {
            score += 4;
        }
        if (value == 30) {
            score += 1;
        } else if (value == 31) {
            score += 2;
        } else if (value == 32) {
            score += 3;
        } else if (value == 33) {
            score += 4;
        }
        return score;
    }
}
