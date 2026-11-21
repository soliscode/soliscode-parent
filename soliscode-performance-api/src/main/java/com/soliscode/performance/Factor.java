/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// A limit on a benchmark's score relative to another benchmark method of the same class, measured in the same run:
/// at most [#max()] times the reference's score on a lower-is-better metric, at least `1 / max` times on a rate.
/// The reference is the case with the same mode, threads or group, and parameters. It holds on every host, since
/// it needs no baseline.
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
@Repeatable(Factors.class)
public @interface Factor {

    /// The name of the reference benchmark method, in the same class.
    ///
    /// @return the method's name
    String reference();

    /// The largest ratio of this benchmark's score to the reference's.
    ///
    /// @return the ratio, above zero
    double max();
}
