package com.soliscode.performance.plugin;

/// One metric of a case as the runner measured it, in the unit it was reported in.
///
/// @param name the metric's name: `score` for a JMH benchmark's primary metric, JMH's name for a secondary one
///             (`gc.alloc.rate.norm`), the scenario's name for a scenario's
/// @param unit the unit it was reported in
/// @param value its value: JMH's score, or a scenario metric's mean over its repeats
/// @param error JMH's error, or for a scenario's metric the same over its repeats: the half-width of the 99.9%
///              Student-t interval
/// @param samples the samples it was measured from
record MeasuredMetric(String name, String unit, double value, double error, int samples) {
}
