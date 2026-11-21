/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.access.owner.sub;

import com.soliscode.architecture.fixture.access.owner.internal.Helper;

/** Uses its own tree's internal package from a subpackage: allowed. */
public class Sub {

    /**
     * A value.
     *
     * @return the helper's
     */
    public int value() {
        return new Helper().value();
    }
}
