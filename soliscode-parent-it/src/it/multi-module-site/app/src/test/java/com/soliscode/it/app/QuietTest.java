package com.soliscode.it.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuietTest {

    @Test
    void sayReturnsLowerCase() {
        assertEquals("ada", new Quiet().say("Ada"));
    }
}
