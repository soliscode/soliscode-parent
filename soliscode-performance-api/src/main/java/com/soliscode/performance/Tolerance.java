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

/// A benchmark's own tolerances for the comparison with its baseline, stricter or looser than the module's, up to
/// the gate's ceilings. An element left at its default (not a number) takes the module's tolerance.
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Tolerance {

    /// The tolerance on a time or rate metric, as a fraction of the baseline (0.05 is 5%).
    ///
    /// @return the fraction, or not a number for the module's
    double time() default Double.NaN;

    /// The tolerance on an allocation metric, in bytes per operation above the baseline.
    ///
    /// @return the bytes, or not a number for the module's
    double allocation() default Double.NaN;

    /// The tolerance on a loss metric, in percentage points above the baseline.
    ///
    /// @return the points, or not a number for the module's
    double loss() default Double.NaN;
}
