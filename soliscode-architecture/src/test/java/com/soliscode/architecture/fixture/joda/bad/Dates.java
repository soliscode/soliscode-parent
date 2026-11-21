/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.joda.bad;

import org.joda.time.LocalDate;

/** Uses Joda-Time. */
public class Dates {

    /**
     * Today.
     *
     * @return a Joda-Time date
     */
    public LocalDate today() {
        return new LocalDate();
    }
}
