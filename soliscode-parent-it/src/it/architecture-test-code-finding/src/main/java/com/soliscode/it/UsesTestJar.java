package com.soliscode.it;

import com.soliscode.it.testjar.Fixture;

/** Main code that uses a class from another project's tests jar. */
public class UsesTestJar {

    /**
     * A value.
     *
     * @return the fixture's
     */
    public int value() {
        return new Fixture().value();
    }
}
