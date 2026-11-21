/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

class GreeterContractTest implements GreeterContract {

    @Override
    public Greeter greeter() {
        return new Greeter();
    }
}
