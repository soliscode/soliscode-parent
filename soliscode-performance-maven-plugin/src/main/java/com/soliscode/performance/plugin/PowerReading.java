/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// One reading of the machine's power, read in the plugin's JVM before measuring and every 60 s while the runner runs:
/// the power source and low-power mode, which make a run noisy (D-6), and the governors and the thermal state, which
/// are recorded (design.md, sections 8.2 and 12.4). A source that does not exist is off (mains, low-power mode off);
/// one that exists but cannot be read is [HostKey#UNKNOWN], which makes the run not checked (`power not read`).
///
/// @param time when it was read
/// @param power `battery`, `mains` or `unknown`
/// @param lowPower `on`, `off` or `unknown`
/// @param governor the CPUs' frequency governors, or `unknown`
/// @param thermal the thermal state, or `unknown`
record PowerReading(Instant time, String power, String lowPower, String governor, String thermal) {

    private static final Pattern MODE = Pattern.compile("(?m)^\\s*(?:lowpowermode|powermode)\\s+(\\d+)\\s*$");

    private static final Pattern LEVEL =
        Pattern.compile("(?m)^\\s*(CPU_Speed_Limit|CPU_Scheduler_Limit)\\s*=\\s*(\\d+)");

    private static final double MILLIDEGREES = 1000.0;

    /// The battery statuses the kernel reports that say what the power is.
    private static final Set<String> KNOWN_STATUS = Set.of("Charging", "Discharging", "Full", "Not charging");

    /// Whether the machine ran on battery.
    boolean onBattery() {
        return "battery".equals(power);
    }

    /// Whether it was in low-power mode.
    boolean inLowPower() {
        return "on".equals(lowPower);
    }

    /// Returns the D-6 sources that exist but could not be read: `power source`, `low-power mode`.
    List<String> unread() {
        List<String> unread = new ArrayList<>();
        if (HostKey.UNKNOWN.equals(power)) {
            unread.add("power source");
        }
        if (HostKey.UNKNOWN.equals(lowPower)) {
            unread.add("low-power mode");
        }
        return unread;
    }

    /// Reads the power now.
    static PowerReading read(final HostSource host, final Instant now) {
        return switch (host.os()) {
            case "macos" -> macos(host, now);
            case "linux" -> linux(host, now);
            default -> new PowerReading(now, HostKey.UNKNOWN, HostKey.UNKNOWN, HostKey.UNKNOWN, HostKey.UNKNOWN);
        };
    }

    private static PowerReading macos(final HostSource host, final Instant now) {
        String power = host.succeeded("pmset", "-g", "batt").map(text -> {
            if (text.contains("'Battery Power'")) {
                return "battery";
            }
            return text.contains("'AC Power'") ? "mains" : HostKey.UNKNOWN;
        }).orElse(HostKey.UNKNOWN);
        // pmset -g without either key is a Mac without the mode: absent, so off
        String lowPower = host.succeeded("pmset", "-g").map(MODE::matcher)
            .map(matcher -> matcher.find() && "1".equals(matcher.group(1)) ? "on" : "off").orElse(HostKey.UNKNOWN);
        String thermal = host.succeeded("pmset", "-g", "therm").map(PowerReading::macosThermal)
            .orElse(HostKey.UNKNOWN);
        return new PowerReading(now, power, lowPower, "none", thermal);
    }

    /// macOS's thermal state: its speed and scheduler limits where a warning was recorded, else `nominal`.
    private static String macosThermal(final String text) {
        List<String> limits = new ArrayList<>();
        Matcher matcher = LEVEL.matcher(text);
        while (matcher.find()) {
            limits.add(matcher.group(1) + "=" + matcher.group(2));
        }
        return limits.isEmpty() ? "nominal" : String.join(" ", limits);
    }

    private static PowerReading linux(final HostSource host, final Instant now) {
        String supplies = "/sys/class/power_supply";
        boolean adapter = false;
        boolean online = false;
        boolean unread = false;
        boolean discharging = false;
        boolean batteryUnread = false;
        Optional<List<String>> listed = host.listing(supplies);
        // a directory that exists but cannot be listed may hold the adapter
        unread |= listed.isEmpty();
        for (final String supply : listed.orElse(List.of())) {
            String path = supplies + "/" + supply + "/";
            if (host.file(path + "scope").map(String::strip).filter("Device"::equals).isPresent()) {
                // a peripheral's battery (a wireless mouse's, a headset's): not the machine's power
                continue;
            }
            Optional<String> type = host.file(path + "type").map(String::strip);
            // a supply whose type cannot be read may be the adapter, so it is unread, not absent
            unread |= type.isEmpty();
            if (type.filter("Battery"::equals).isPresent()) {
                Optional<String> status = host.file(path + "status").map(String::strip);
                discharging |= status.filter("Discharging"::equals).isPresent();
                // a status that cannot be read, or that the driver reports Unknown, does not show mains
                batteryUnread |= status.filter(KNOWN_STATUS::contains).isEmpty();
            } else if (type.isPresent()) {
                // every other type is an external supply: Mains, USB, USB_C, USB_PD and the like
                adapter = true;
                Optional<String> state = host.file(path + "online").map(String::strip);
                online |= state.filter("1"::equals).isPresent();
                unread |= state.filter(value -> value.equals("0") || value.equals("1")).isEmpty();
            }
        }
        // an unread battery matters only where no external supply is listed to say what the power is
        return new PowerReading(now, linuxPower(adapter, online, unread || (batteryUnread && !adapter), discharging),
            linuxLowPower(host),
            governors(host), linuxThermal(host));
    }

    /// Mains where an external supply is online; unknown where a supply could not be read; battery where every
    /// external supply is offline, or where none is listed and a battery is discharging; else mains.
    private static String linuxPower(final boolean adapter, final boolean online, final boolean unread,
                                     final boolean discharging) {
        if (online) {
            return "mains";
        }
        if (unread) {
            return HostKey.UNKNOWN;
        }
        return adapter || discharging ? "battery" : "mains";
    }

    /// `power-saver` is low-power mode. No `powerprofilesctl`, or one that says no service provides its D-Bus name,
    /// is no profile, so off; one that fails otherwise may hide a daemon in `power-saver`, so it is unread.
    private static String linuxLowPower(final HostSource host) {
        Optional<HostSource.Output> profile = host.command("powerprofilesctl", "get");
        if (profile.isEmpty()) {
            return "off";
        }
        if (profile.get().exit() != 0) {
            String errors = profile.get().errors() + profile.get().text();
            return errors.contains("ServiceUnknown") || errors.contains("NameHasNoOwner") ? "off" : HostKey.UNKNOWN;
        }
        return "power-saver".equals(profile.get().text().strip()) ? "on" : "off";
    }

    private static String governors(final HostSource host) {
        String cpufreq = "/sys/devices/system/cpu/cpufreq";
        TreeSet<String> governors = new TreeSet<>();
        for (final String policy : host.directory(cpufreq)) {
            host.file(cpufreq + "/" + policy + "/scaling_governor").map(String::strip)
                .filter(governor -> !governor.isEmpty()).ifPresent(governors::add);
        }
        return governors.isEmpty() ? "none" : String.join(" ", governors);
    }

    /// The highest temperature of the thermal zones, in degrees Celsius, or `none` where there is no zone.
    private static String linuxThermal(final HostSource host) {
        String thermal = "/sys/class/thermal";
        Optional<Double> highest = Optional.empty();
        for (final String zone : host.directory(thermal)) {
            if (zone.startsWith("thermal_zone")) {
                Optional<Double> temperature = host.file(thermal + "/" + zone + "/temp").map(String::strip)
                    .filter(value -> value.matches("-?\\d+")).map(value -> Double.parseDouble(value) / MILLIDEGREES);
                if (temperature.isPresent() && highest.map(value -> temperature.get() > value).orElse(true)) {
                    highest = temperature;
                }
            }
        }
        return highest.map(value -> Report.number(value) + " C").orElse("none");
    }
}
