/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/* Generated SBE (Simple Binary Encoding) message codec: a stand-in for what sbe-tool writes */
package com.soliscode.it.codec.sbe.generated;

/// Encodes a greeting message, as an SBE codec does. A stand-in for a class sbe-tool generates, which a
/// child does not write or test.
@SuppressWarnings("all")
public final class GreetingEncoder {

    /// The message's template id.
    public static final int TEMPLATE_ID = 1;

    /// The encoded bytes.
    private final byte[] buffer = new byte[64];

    /// The encoded length.
    private int limit;

    /// Creates an encoder.
    public GreetingEncoder() {
        this.limit = 0;
    }

    /// Writes a byte.
    ///
    /// @param value the byte
    /// @return this encoder
    public GreetingEncoder put(final byte value) {
        buffer[limit] = value;
        limit = limit + 1;
        return this;
    }

    /// Writes a short, high byte first.
    ///
    /// @param value the short
    /// @return this encoder
    public GreetingEncoder putShort(final short value) {
        put((byte) (value >> 8));
        put((byte) value);
        return this;
    }

    /// Writes an int, high byte first.
    ///
    /// @param value the int
    /// @return this encoder
    public GreetingEncoder putInt(final int value) {
        putShort((short) (value >> 16));
        putShort((short) value);
        return this;
    }

    /// Returns the encoded length.
    ///
    /// @return the length
    public int encodedLength() {
        return limit;
    }

    /// Clears the encoder.
    ///
    /// @return this encoder
    public GreetingEncoder reset() {
        limit = 0;
        return this;
    }
}
