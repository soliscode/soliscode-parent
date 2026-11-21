/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.app;

import com.soliscode.it.core.Words;

/// Says words quietly.
public final class Quiet {

    /// Creates a quiet speaker.
    public Quiet() {
        // nothing to set up
    }

    /// Returns a word said quietly.
    ///
    /// @param word the word
    /// @return the word in lower case
    public String say(final String word) {
        return Words.lower(word);
    }
}
