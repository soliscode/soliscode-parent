/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Maps codes to values, in three ways.
public final class Codes {

    /// Creates the mapping.
    public Codes() {
        // nothing to set up
    }

    /// Maps a code by a chain of 15 conditions: complexity 16, over the limit.
    ///
    /// @param code the code
    /// @return its value
    public int overLimit(final int code) {
        if (code == 0) {
            return 0;
        } else if (code == 1) {
            return 10;
        } else if (code == 2) {
            return 20;
        } else if (code == 3) {
            return 30;
        } else if (code == 4) {
            return 40;
        } else if (code == 5) {
            return 50;
        } else if (code == 6) {
            return 60;
        } else if (code == 7) {
            return 70;
        } else if (code == 8) {
            return 80;
        } else if (code == 9) {
            return 90;
        } else if (code == 10) {
            return 100;
        } else if (code == 11) {
            return 110;
        } else if (code == 12) {
            return 120;
        } else if (code == 13) {
            return 130;
        } else if (code == 14) {
            return 140;
        }
        return -1;
    }

    /// Maps a code by a chain of 14 conditions: complexity 15, at the limit.
    ///
    /// @param code the code
    /// @return its value
    public int atLimit(final int code) {
        if (code == 0) {
            return 0;
        } else if (code == 1) {
            return 10;
        } else if (code == 2) {
            return 20;
        } else if (code == 3) {
            return 30;
        } else if (code == 4) {
            return 40;
        } else if (code == 5) {
            return 50;
        } else if (code == 6) {
            return 60;
        } else if (code == 7) {
            return 70;
        } else if (code == 8) {
            return 80;
        } else if (code == 9) {
            return 90;
        } else if (code == 10) {
            return 100;
        } else if (code == 11) {
            return 110;
        } else if (code == 12) {
            return 120;
        } else if (code == 13) {
            return 130;
        }
        return -1;
    }

    /// Maps a code by a switch of 15 cases: complexity 16, since each case counts.
    ///
    /// @param code the code
    /// @return its value
    public int bySwitch(final int code) {
        switch (code) {
            case 0:
                return 0;
            case 1:
                return 10;
            case 2:
                return 20;
            case 3:
                return 30;
            case 4:
                return 40;
            case 5:
                return 50;
            case 6:
                return 60;
            case 7:
                return 70;
            case 8:
                return 80;
            case 9:
                return 90;
            case 10:
                return 100;
            case 11:
                return 110;
            case 12:
                return 120;
            case 13:
                return 130;
            case 14:
                return 140;
            default:
                return -1;
        }
    }
}
