/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.a;

import com.soliscode.it.a.internal.Helper;

/** Uses its own tree's internal package: allowed. */
public class Owner {

    /**
     * A value.
     *
     * @return the helper's
     */
    public int value() {
        return new Helper().value();
    }
}
