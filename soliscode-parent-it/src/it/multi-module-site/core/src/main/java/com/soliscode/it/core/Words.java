/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.core;

import java.util.Locale;

/// Changes the case of words.
public final class Words {

    private Words() {
    }

    /// Returns a word in upper case.
    ///
    /// @param word the word
    /// @return the word in upper case
    public static String upper(final String word) {
        return word.toUpperCase(Locale.ROOT);
    }

    /// Returns a word in lower case. Only app's tests call it, so core's own coverage report shows it not run.
    ///
    /// @param word the word
    /// @return the word in lower case
    public static String lower(final String word) {
        return word.toLowerCase(Locale.ROOT);
    }
}
