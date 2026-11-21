/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// The tests every greeter passes, kept in main code as an interface of test methods, as soliscode-test keeps
/// its contracts.
public interface GreeterContract {

    /// Returns the greeter under test.
    ///
    /// @return the greeter
    Greeter greeter();

    /// Tests that a greeter greets a name.
    @Test
    default void greet_name_returnsGreeting() {
        assertEquals("Hello, Ada", greeter().greet("Ada"));
    }
}
