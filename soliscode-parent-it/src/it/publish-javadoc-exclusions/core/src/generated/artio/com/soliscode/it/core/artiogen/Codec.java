/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.core.artiogen;

/// Stands in for a generated codec, which the published Javadoc leaves out.
public final class Codec {

    private Codec() {
    }

    /// Returns the encoded length of a message.
    ///
    /// @param fields the message's fields
    /// @return its length
    public static int encodedLength(final int fields) {
        return fields * 2;
    }
}
