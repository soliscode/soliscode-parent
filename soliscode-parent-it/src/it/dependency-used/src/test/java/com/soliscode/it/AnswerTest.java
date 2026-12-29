/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonToken;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests [Answer]. */
class AnswerTest {
    @Test
    void findsTheLibrary() throws ClassNotFoundException {
        assertEquals("StringUtils", Answer.library());
    }

    @Test
    void usesTheOtherLibrary() {
        assertEquals("{", JsonToken.START_OBJECT.asString());
        assertEquals(0, Answer.modules());
    }
}
