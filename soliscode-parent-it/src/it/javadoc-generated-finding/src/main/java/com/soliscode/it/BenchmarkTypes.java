/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import com.soliscode.it.jmh_generated.GreetingBenchmark_jmhType;

/// Names a class JMH generates, so that the Javadoc gate must resolve a generated type that hand-written code
/// uses, as a child's code uses its generated codecs.
public final class BenchmarkTypes {

    /// Not instantiated.
    private BenchmarkTypes() {
    }

    /// Returns the state class JMH generates for [GreetingBenchmark].
    ///
    /// @return the generated state class
    public static Class<GreetingBenchmark_jmhType> stateType() {
        return GreetingBenchmark_jmhType.class;
    }
}
