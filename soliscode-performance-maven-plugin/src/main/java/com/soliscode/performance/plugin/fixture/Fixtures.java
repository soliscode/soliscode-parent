package com.soliscode.performance.plugin.fixture;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/// The fixtures a run reads in place of the real sources.
///
/// @param hostFactors the host key's factors, which replace the real ones
/// @param machine the machine's readings, which replace the real ones
/// @param raw the runner's raw output, written in place of each launch of the runner
public record Fixtures(Optional<Map<String, String>> hostFactors, Optional<List<MachineReading>> machine,
                       Optional<RawFixture> raw) {

    /// Copies the factors and the readings.
    ///
    /// @param hostFactors the host key's factors
    /// @param machine the machine's readings
    /// @param raw the runner's raw output
    public Fixtures {
        hostFactors = hostFactors.map(Map::copyOf);
        machine = machine.map(List::copyOf);
    }
}
