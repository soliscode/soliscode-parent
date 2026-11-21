/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.a;

import com.soliscode.it.b.Beta;

/** Uses {@link com.soliscode.it.b.Beta}, which uses this class: a cycle. */
public class Alpha {

    /**
     * The other side.
     *
     * @return a new {@link Beta}
     */
    public Beta beta() {
        return new Beta();
    }
}
