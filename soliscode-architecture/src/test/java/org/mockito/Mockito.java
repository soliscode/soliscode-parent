/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package org.mockito;

/** A stand-in for Mockito, which ArchUnit knows by its package. */
public final class Mockito {

    private Mockito() {
    }

    /**
     * Does nothing.
     *
     * @param value anything
     * @return the value
     */
    public static Object mock(final Object value) {
        return value;
    }
}
