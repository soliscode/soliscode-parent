/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.cycles.bad.b;

import com.soliscode.architecture.fixture.cycles.bad.a.Alpha;

/** Uses {@link Alpha}, which uses this class. */
public class Beta {

    /**
     * The other side.
     *
     * @return a new {@link Alpha}
     */
    public Alpha alpha() {
        return new Alpha();
    }
}
