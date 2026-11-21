/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.b;

import com.soliscode.it.a.internal.Helper;

/** Uses the {@code a} tree's internal package: refused. */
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
