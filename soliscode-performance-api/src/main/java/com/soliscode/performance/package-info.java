/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/// The SolisCode performance gate's API: what a module's benchmarks declare ([Factor], [AllocationBound],
/// [Tolerance]), the scenario contract ([PerformanceScenario]) and the A/B configuration contract
/// ([ComparisonConfiguration]). soliscode-parent's docs/design/performance/design.md, sections 4 and 10, says how
/// the gate reads each.
package com.soliscode.performance;
