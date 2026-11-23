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
    /// @apiNote A tag of the parent's, which the published Javadoc must render.
    /// @complexity Linear in the word's length.
    public static String upper(final String word) {
        return word.toUpperCase(Locale.ROOT);
    }
}
