/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// A bound on what a benchmark allocates: JMH's `gc.alloc.rate.norm` is below [#bytesPerOp()]. The runner turns
/// JMH's `gc` profiler on for every benchmark that declares one, a missing metric fails, and the bound is checked on
/// every host and every run.
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface AllocationBound {

    /// The bound, in bytes per operation.
    ///
    /// @return the bound, at least zero
    double bytesPerOp();
}
