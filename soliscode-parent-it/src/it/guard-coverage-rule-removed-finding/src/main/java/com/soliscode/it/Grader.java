/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Grades scores.
public final class Grader {

    /// Creates a grader.
    public Grader() {
        // nothing to set up
    }

    /// Returns the grade for a score: complexity 6, of which the tests cover 3, so it misses 3, at the limit.
    ///
    /// @param score the score, from 0 to 100
    /// @return the grade, from A to F
    public String grade(final int score) {
        if (score >= 90) {
            return "A";
        }
        if (score >= 80) {
            return "B";
        }
        if (score >= 70) {
            return "C";
        }
        if (score >= 60) {
            return "D";
        }
        if (score >= 50) {
            return "E";
        }
        return "F";
    }

    /// Returns the band of a score: complexity 3 and no test, so it misses 3, at the limit.
    ///
    /// @param score the score, from 0 to 100
    /// @return the band
    public String band(final int score) {
        return score >= 90 ? "high" : score >= 50 ? "middle" : "low";
    }

    /// Returns the letter of a score: complexity 4 and no test, so it misses 4, over the limit.
    ///
    /// @param score the score, from 0 to 100
    /// @return the letter
    public String letter(final int score) {
        return score >= 90 ? "A" : score >= 80 ? "B" : score >= 70 ? "C" : "F";
    }
}
