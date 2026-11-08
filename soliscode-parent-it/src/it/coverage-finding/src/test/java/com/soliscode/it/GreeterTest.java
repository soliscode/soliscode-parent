package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterTest {

    @Test
    void greet_name_returnsGreeting() {
        assertEquals("Hello, Ada", new Greeter().greet("Ada"));
    }
}
