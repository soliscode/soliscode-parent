package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreetingBenchmarkTest {

    @Test
    void greetReturnsGreeting() {
        assertEquals("Hello, Ada", new GreetingBenchmark().greet());
    }

    @Test
    void stateTypeExtendsBenchmark() {
        assertEquals(true, GreetingBenchmark.class.isAssignableFrom(BenchmarkTypes.stateType()));
    }
}
