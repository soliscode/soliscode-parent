/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.soliscode.performance.plugin.fixture.MachineReading;

/// The machine's state over a run (design.md, sections 8.2 and 12.4): its readings, `before` from the quiet wait and
/// one per window of every launch, `during` and the last `after`; the windows the runner measured; the power
/// readings; the wait; whether the machine was kept awake and whether it slept.
///
/// @param readings the readings, in order
/// @param windows each launch's windows, as the runner wrote them
/// @param power the power readings, in order
/// @param quietWait how the quiet wait went
/// @param awake whether something kept the machine awake; empty with the machine fixture
/// @param slept whether the machine slept during a launch
record MachineState(List<MachineReading> readings, List<Map<String, Object>> windows, List<PowerReading> power,
                    QuietWait.Result quietWait, Optional<Boolean> awake, boolean slept) {

    MachineState {
        readings = List.copyOf(readings);
        windows = List.copyOf(windows);
        power = List.copyOf(power);
    }

    /// The state the machine fixture gives: its readings alone.
    static MachineState fixture(final List<MachineReading> readings, final QuietWait.Result wait) {
        return new MachineState(readings, List.of(), List.of(), wait, Optional.empty(), false);
    }

    /// Whether any reading is noisy.
    boolean noisy() {
        return readings.stream().anyMatch(MachineReading::noisy);
    }

    /// Whether any reading could not be measured.
    boolean unmeasured() {
        return readings.isEmpty() || readings.stream().anyMatch(reading -> !reading.measured());
    }

    /// The power sources that exist but some reading could not read, which make the run not checked.
    List<String> unreadPower() {
        Set<String> unread = new LinkedHashSet<>();
        power.forEach(reading -> unread.addAll(reading.unread()));
        return new ArrayList<>(unread);
    }
}
