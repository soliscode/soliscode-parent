/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class UntaggedIT {

    @Test
    void writesItsMarker() throws IOException {
        Markers.write("UntaggedIT");
    }
}
