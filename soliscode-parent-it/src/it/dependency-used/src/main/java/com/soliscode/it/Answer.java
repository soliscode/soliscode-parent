/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Answer. */
public final class Answer {
    private Answer() { }

    /**
     * Answers.
     *
     * @return the answer
     * @throws ClassNotFoundException if the library is missing
     */
    public static String library() throws ClassNotFoundException {
        return Class.forName("org.apache.commons.lang3.StringUtils").getSimpleName();
    }

    /**
     * Counts the modules a new mapper has.
     *
     * @return the count
     */
    public static int modules() {
        return new ObjectMapper().getRegisteredModuleIds().size();
    }
}
