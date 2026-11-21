/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.architecture.fixture.cycles.good.a;

import com.soliscode.architecture.fixture.cycles.good.b.Lower;

/** Uses {@link Lower}, which uses nothing back: no cycle. */
public class Upper {

    /**
     * The lower side.
     *
     * @return a new {@link Lower}
     */
    public Lower lower() {
        return new Lower();
    }
}
