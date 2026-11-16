package com.soliscode.it;

import org.junit.jupiter.api.Assertions;

/** Main code that uses JUnit. */
public class UsesJUnit {

    /**
     * Checks a value.
     *
     * @param value the value
     */
    public void check(final String value) {
        Assertions.assertFalse(value.isEmpty());
    }
}
