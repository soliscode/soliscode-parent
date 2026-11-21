/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin.fixture;

/// One reading of the machine's state: before measuring, during the run, or at its end (design.md, section 8.2).
///
/// @param when `before`, `during` or `after`
/// @param load the load: the load average before measuring, the foreign CPU during and at the end, in cores
/// @param logicalCores the logical cores
/// @param onBattery whether the machine ran on battery
/// @param lowPower whether it was in low-power mode
/// @param measured whether the load could be measured; when it could not, the others mean nothing
public record MachineReading(String when, double load, int logicalCores, boolean onBattery, boolean lowPower,
                             boolean measured) {

    /// Returns whether the reading makes the run noisy: a load above a quarter of the logical cores, on battery, or
    /// in low-power mode (D-6).
    ///
    /// @return whether it is noisy
    public boolean noisy() {
        return measured && (load > logicalCores / 4.0 || onBattery || lowPower);
    }
}
