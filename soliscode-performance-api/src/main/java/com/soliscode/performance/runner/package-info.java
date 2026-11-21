/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/// The runner the performance gate's plugin starts in a JVM of its own, on a module's test class path: it runs the
/// module's JMH benchmarks, each with forks of its own, and its scenarios, each point in a fresh JVM, and writes what
/// they measured under the run's raw directory ([RunnerFiles]). soliscode-parent's docs/design/performance/design.md,
/// sections 4 and 5.1, says what it runs and writes.
package com.soliscode.performance.runner;
