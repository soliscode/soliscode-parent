/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.io.IOException;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("release")
class ReleaseIT {

    @Test
    void writesItsMarker() throws IOException {
        Markers.write("ReleaseIT");
    }
}
