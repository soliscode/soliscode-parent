/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.b;

import com.soliscode.it.a.Alpha;

/** Uses {@link com.soliscode.it.a.Alpha}, which uses this class. */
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
