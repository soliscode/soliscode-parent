package com.soliscode.it;

/** Throws a generic exception. */
public class Thrower {

    /**
     * Refuses an empty name.
     *
     * @param name a name
     */
    public void check(final String name) {
        if (name.isEmpty()) {
            throw new RuntimeException("empty");
        }
    }
}
