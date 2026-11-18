package com.soliscode.performance;

import java.util.Objects;

/// Checks of the names the API's records hold.
final class Names {

    private Names() {
    }

    static void requireName(final String value, final String what) {
        Objects.requireNonNull(value, what);
        if (value.isBlank()) {
            throw new IllegalArgumentException(what + " is blank");
        }
    }
}
