/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.io.IOException;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("on-demand")
class OnDemandIT {

    @Test
    void writesItsMarker() throws IOException {
        Markers.write("OnDemandIT");
    }
}
