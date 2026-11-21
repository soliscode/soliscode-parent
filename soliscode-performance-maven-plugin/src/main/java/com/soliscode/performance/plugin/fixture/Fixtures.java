/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin.fixture;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/// The fixtures a run reads in place of the real sources.
///
/// @param hostFactors the host key's factors, which replace the real ones
/// @param machine the machine's readings, which replace the real ones
/// @param raw the runner's raw output, written in place of each launch of the runner
/// @param simulatedClock whether the quiet wait runs on a simulated clock, whose sleep advances it at once
public record Fixtures(Optional<Map<String, String>> hostFactors, Optional<List<MachineReading>> machine,
                       Optional<RawFixture> raw, boolean simulatedClock) {

    /// Copies the factors and the readings.
    ///
    /// @param hostFactors the host key's factors
    /// @param machine the machine's readings
    /// @param raw the runner's raw output
    /// @param simulatedClock whether the quiet wait's clock is simulated
    public Fixtures {
        hostFactors = hostFactors.map(Map::copyOf);
        machine = machine.map(List::copyOf);
    }

    /// Returns the fixtures with the real clock for the quiet wait (but where the machine fixture is given, which
    /// always has a simulated one).
    ///
    /// @param hostFactors the host key's factors
    /// @param machine the machine's readings
    /// @param raw the runner's raw output
    /// @return the fixtures
    public static Fixtures of(final Optional<Map<String, String>> hostFactors,
                              final Optional<List<MachineReading>> machine, final Optional<RawFixture> raw) {
        return new Fixtures(hostFactors, machine, raw, false);
    }
}
