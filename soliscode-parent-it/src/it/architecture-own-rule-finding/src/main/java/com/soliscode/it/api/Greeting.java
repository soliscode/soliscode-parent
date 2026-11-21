/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.api;

import com.soliscode.it.impl.Greeter;

/** The api, which here depends on the implementation: this library's own rule refuses it. */
public final class Greeting {

    /** The greeting's word. */
    public static final String WORD = new Greeter().word();

    private Greeting() {
    }
}
