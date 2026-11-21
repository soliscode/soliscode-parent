/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

/// The service contract through which the performance gate's plugin reads fixtures in place of the host, the machine
/// and the runner: implemented only by `soliscode-performance-fixtures`, which only soliscode-parent's own child
/// projects have as the plugin's dependency (soliscode-parent's docs/design/performance/design.md, sections 12.2 and
/// 12.3). Without an implementation on the plugin's class path, a fixture property fails the run.
package com.soliscode.performance.plugin.fixture;
