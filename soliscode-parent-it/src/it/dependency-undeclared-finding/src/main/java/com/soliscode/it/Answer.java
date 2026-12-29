/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Answer. */
public final class Answer {
    private Answer() { }

    /**
     * Answers.
     *
     * @return the answer
     */
    public static String name() {
        return new ObjectMapper().getFactory().getFormatName() + JsonToken.START_OBJECT;
    }
}
