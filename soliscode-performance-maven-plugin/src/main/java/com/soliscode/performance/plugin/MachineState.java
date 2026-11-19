package com.soliscode.performance.plugin;

import java.lang.management.ManagementFactory;
import java.util.List;

import com.soliscode.performance.plugin.fixture.MachineReading;

/// The machine's state over a run: its readings before measuring, during the run and at its end (design.md, sections
/// 8.2 and 12.3).
///
/// @param readings the readings, in order
record MachineState(List<MachineReading> readings) {

    MachineState {
        readings = List.copyOf(readings);
    }

    /// Returns the reading before measuring, as #26 reads it: the load average, which nothing of the run's adds to yet.
    static MachineReading before() {
        double load = ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
        return new MachineReading("before", load, Runtime.getRuntime().availableProcessors(), false, false,
            load >= 0);
    }

    /// Returns the real state: the reading before, and the end as not measured, since only #27's foreign CPU reads
    /// it without counting the run's own threads (D-19).
    static MachineState real(final MachineReading before) {
        return new MachineState(List.of(before, new MachineReading("after", Double.NaN,
            Runtime.getRuntime().availableProcessors(), false, false, false)));
    }

    /// Whether any reading is noisy.
    boolean noisy() {
        return readings.stream().anyMatch(MachineReading::noisy);
    }

    /// Whether any reading could not be measured.
    boolean unmeasured() {
        return readings.isEmpty() || readings.stream().anyMatch(reading -> !reading.measured());
    }
}
