/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.core.artiogen.decoder;

/// Stands in for a generated decoder, in a subpackage of the generated one, as Artio writes its builders and
/// decoders.
public final class LogonDecoder {

    private LogonDecoder() {
    }

    public static boolean isLogon(final char type) {
        return type == 'A';
    }
}
