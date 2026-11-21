/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/* Generated Fix Gateway message codec: a stand-in for what Artio's codec generator writes */
package com.soliscode.it.artiogen;

/// Decodes a FIX logon message, as an Artio codec does. A stand-in for a class Artio generates, which a child
/// does not write or test.
@SuppressWarnings("all")
public final class LogonDecoder {

    /// The FIX tag of the heartbeat interval.
    public static final int HEART_BT_INT = 108;

    /// The heartbeat interval.
    private int heartBtInt;

    /// Whether the interval was present.
    private boolean hasHeartBtInt;

    /// Creates a decoder.
    public LogonDecoder() {
        this.heartBtInt = 0;
        this.hasHeartBtInt = false;
    }

    /// Reads one tag and its value.
    ///
    /// @param tag the tag
    /// @param value the value
    /// @return whether the tag was known
    public boolean decode(final int tag, final int value) {
        if (tag == HEART_BT_INT) {
            heartBtInt = value;
            hasHeartBtInt = true;
            return true;
        }
        return false;
    }

    /// Returns the heartbeat interval.
    ///
    /// @return the interval
    public int heartBtInt() {
        return heartBtInt;
    }

    /// Returns whether the interval was present.
    ///
    /// @return whether it was present
    public boolean hasHeartBtInt() {
        return hasHeartBtInt;
    }

    /// Clears the decoder.
    public void reset() {
        heartBtInt = 0;
        hasHeartBtInt = false;
    }
}
