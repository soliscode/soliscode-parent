/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package org.joda.time;

/**
 * A stand-in for Joda-Time's {@code LocalDate}, under its name: the enforcer bans the joda-time artifact (#39), so the
 * architecture gate's rule is shown on a class of that package that arrives without its coordinates.
 */
public final class LocalDate {

    private LocalDate() {
    }

    /**
     * Today.
     *
     * @return a date
     */
    public static LocalDate now() {
        return new LocalDate();
    }
}
