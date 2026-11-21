/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.access.other;

import com.soliscode.architecture.fixture.access.owner.internal.Helper;

/** Uses another tree's internal package: refused. */
public class Outsider {

    /**
     * A value.
     *
     * @return the helper's
     */
    public int value() {
        return new Helper().value();
    }
}
