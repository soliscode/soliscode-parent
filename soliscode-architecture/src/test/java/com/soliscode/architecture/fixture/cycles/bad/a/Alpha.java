/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.cycles.bad.a;

import com.soliscode.architecture.fixture.cycles.bad.b.Beta;

/** Uses {@link Beta}, which uses this class: a cycle between two packages. */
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
