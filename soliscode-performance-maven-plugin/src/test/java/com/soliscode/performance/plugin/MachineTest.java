/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import com.soliscode.performance.plugin.fixture.MachineReading;
import com.soliscode.performance.runner.RunnerFiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// The machine's readers apart from a run: the quiet wait on a simulated clock, `cpuSet`, the windows and the power
/// around them, the power that cannot be read, keeping the machine awake, the power poll and the `host-key` goal
/// (design.md, section 12.4).
class MachineTest {

    private static final Instant NOW = Instant.parse("2026-11-18T12:00:00Z");

    private static final MachineReading QUIET = new MachineReading("before", 0.5, 8, false, false, true);

    private static final MachineReading NOISY = new MachineReading("before", 6, 8, false, false, true);

    @TempDir
    private Path directory;

    private final List<String> lines = new ArrayList<>();

    private final LogSink log = new LogSink() {
        @Override
        public void info(final String line) {
            lines.add("INFO " + line);
        }

        @Override
        public void warn(final String line) {
            lines.add("WARN " + line);
        }
    };

    @Test
    @DisplayName("The quiet wait ends at once when quiet, after a while on a machine that quiets, or after 30 minutes")
    void quietWait() {
        Machine.WaitClock clock = Machine.WaitClock.simulated();

        QuietWait.Waited quiet = QuietWait.run(() -> new QuietWait.Read(QUIET, Optional.empty()), clock, log, "p: ");
        assertThat(quiet.result()).isEqualTo(new QuietWait.Result(0, true, "quiet"));

        List<MachineReading> readings = new ArrayList<>(List.of(NOISY, NOISY, QUIET));
        QuietWait.Waited quiets = QuietWait.run(() -> new QuietWait.Read(readings.removeFirst(), Optional.empty()),
            clock, log, "p: ");
        assertThat(quiets.result()).isEqualTo(new QuietWait.Result(60, true, "quiet"));
        assertThat(lines).contains("INFO p: waiting for a quiet machine (load 6.000 of 8 cores, a quarter 2.000), 0 of "
            + "30 minutes");

        QuietWait.Waited noisy = QuietWait.run(() -> new QuietWait.Read(NOISY, Optional.empty()), clock, log, "p: ");
        assertThat(noisy.result()).isEqualTo(new QuietWait.Result(1800, false, "stayed noisy"));
        assertThat(noisy.before()).isEqualTo(NOISY);
        assertThat(lines).filteredOn(line -> line.startsWith("INFO p: waiting")).hasSize(1 + 30);
        assertThat(lines.getLast()).isEqualTo("WARN p: the machine stayed noisy for 30 minutes (load 6.000 of 8 "
            + "cores, a quarter 2.000), so it is measured anyway, and the run is not checked");
    }

    @Test
    @DisplayName("A load or power that cannot be read ends the wait at once, since waiting cannot change it")
    void quietWaitUnread() {
        Machine.WaitClock clock = Machine.WaitClock.simulated();
        MachineReading unmeasured = new MachineReading("before", -1, 8, false, false, false);

        assertThat(QuietWait.run(() -> new QuietWait.Read(unmeasured, Optional.empty()), clock, log, "p: ").result())
            .isEqualTo(new QuietWait.Result(0, false, "load not measured"));
        PowerReading unread = new PowerReading(NOW, HostKey.UNKNOWN, "off", "none", "nominal");
        QuietWait.Waited waited = QuietWait.run(() -> new QuietWait.Read(QUIET, Optional.of(unread)), clock, log,
            "p: ");
        assertThat(waited.result()).isEqualTo(new QuietWait.Result(0, false, "power not read"));
        assertThat(waited.power()).containsExactly(unread);
        assertThat(lines.getLast()).startsWith("WARN p: the machine's [power source] cannot be read");
        assertThat(QuietWait.describe(new MachineReading("before", 0, 8, true, true, true)))
            .isEqualTo("load 0.000 of 8 cores, a quarter 2.000, on battery, in low-power mode");
    }

    @Test
    @DisplayName("An interrupted wait stops, and the real clock sleeps")
    void interrupted() throws Exception {
        Machine.WaitClock real = Machine.WaitClock.real();
        long before = real.millis();
        real.sleep(Duration.ofMillis(5));
        assertThat(real.millis()).isGreaterThanOrEqualTo(before + 5);

        Thread.currentThread().interrupt();
        QuietWait.Waited waited = QuietWait.run(() -> new QuietWait.Read(NOISY, Optional.empty()), real, log, "p: ");
        assertThat(Thread.interrupted()).isTrue();
        assertThat(waited.result().reason()).isEqualTo("interrupted");
    }

    @Test
    @DisplayName("A cpuSet is checked, then applied where taskset gives it whole, and keyed as it was applied")
    void cpuSet() throws Exception {
        assertThat(CpuSet.of(Optional.empty(), linux(Map.of()))).isEqualTo(CpuSet.UNPINNED);
        assertThat(CpuSet.UNPINNED.factor()).isEqualTo(CpuSet.NONE);
        assertThat(CpuSet.UNPINNED.recorded()).isEqualTo(CpuSet.NONE);
        assertThatThrownBy(() -> CpuSet.of(Optional.of("two"), linux(Map.of())))
            .hasMessageContaining("the cpuSet two is not a CPU list");
        assertThatThrownBy(() -> CpuSet.of(Optional.of("2-5,x"), linux(Map.of())))
            .hasMessageContaining("the cpuSet 2-5,x is not a CPU list");

        CpuSet mac = CpuSet.of(Optional.of("2-5"), TestMachine.host("'AC Power'"));
        assertThat(mac.applied()).isFalse();
        assertThat(mac.factor()).isEqualTo(CpuSet.NONE);
        assertThat(mac.recorded()).isEqualTo("2-5 (not applied: macos cannot pin a process to CPUs)");

        CpuSet missing = CpuSet.of(Optional.of("2-5"), linux(Map.of()));
        assertThat(missing.why()).contains("taskset is not on the path");
        assertThat(missing.prefix()).isEmpty();

        String probe = "taskset -c 0,2-3 grep Cpus_allowed_list /proc/self/status";
        CpuSet applied = CpuSet.of(Optional.of("0,2-3"), linux(Map.of(probe,
            HostSource.Output.of(0, "Cpus_allowed_list:\t0,2,3\n"))));
        assertThat(applied.applied()).isTrue();
        assertThat(applied.factor()).isEqualTo("0,2-3");
        assertThat(applied.prefix()).containsExactly("taskset", "-c", "0,2-3");
        assertThat(applied.recorded()).isEqualTo("0,2-3 (applied)");

        assertThatThrownBy(() -> CpuSet.of(Optional.of("0,2-3"), linux(Map.of(probe,
            new HostSource.Output(1, "", "taskset: failed to set pid's affinity: Invalid argument\n")))))
            .isInstanceOf(GateException.class).hasMessageContaining("exited 1 (taskset: failed to set pid's affinity");
        assertThatThrownBy(() -> CpuSet.of(Optional.of("0,2-3"), linux(Map.of(probe,
            HostSource.Output.of(0, "Cpus_allowed_list:\t2-3\n")))))
            .hasMessageContaining("may run on 2-3 alone");
        assertThatThrownBy(() -> CpuSet.of(Optional.of("0,2-3"), linux(Map.of(probe,
            HostSource.Output.of(0, "no such line\n")))))
            .isInstanceOf(GateException.class).hasMessageContaining("may run on no such line alone");
        assertThat(CpuSet.cpus("0,2,4-7")).containsExactly(0, 2, 4, 5, 6, 7);
    }

    @Test
    @DisplayName("Each window is a reading, on battery if a power reading around it is; no load.json is unmeasured")
    void windows() throws Exception {
        long start = NOW.toEpochMilli();
        Files.writeString(directory.resolve(RunnerFiles.LOAD), "{\"windows\":["
            + "{\"startMillis\":" + start + ",\"endMillis\":" + (start + 60_000) + ",\"foreignCores\":0.5,"
            + "\"measured\":true},"
            + "{\"startMillis\":" + (start + 60_000) + ",\"endMillis\":" + (start + 70_000) + ",\"foreignCores\":null,"
            + "\"measured\":false,\"cause\":\"a sample failed\"}]}");
        List<PowerReading> power = List.of(power(start - 1000, "mains"), power(start + 30_000, "battery"),
            power(start + 80_000, "mains"));

        LoadWindows.Launch launch = LoadWindows.read(directory, power, 8);

        assertThat(launch.readings()).hasSize(2);
        assertThat(launch.readings().getFirst().load()).isEqualTo(0.5);
        assertThat(launch.readings().getFirst().onBattery()).isTrue();
        assertThat(launch.readings().getFirst().measured()).isTrue();
        assertThat(launch.readings().get(1).measured()).isFalse();
        assertThat(launch.windows().getFirst()).containsEntry("launch", String.valueOf(directory.getFileName()));
        assertThat(LoadWindows.around(power, start + 81_000, start + 90_000)).containsExactly(power.getLast());
        assertThat(LoadWindows.around(List.of(), start, start)).isEmpty();

        Files.writeString(directory.resolve(RunnerFiles.LOAD), "{\"windows\":[]}");
        assertThat(LoadWindows.read(directory, power, 8).readings()).singleElement()
            .satisfies(reading -> assertThat(reading.measured()).isFalse());
        Files.delete(directory.resolve(RunnerFiles.LOAD));
        assertThat(LoadWindows.read(directory, power, 8).windows()).singleElement()
            .satisfies(window -> assertThat(window).containsEntry("cause", "the runner wrote no load.json"));
    }

    @Test
    @DisplayName("Power that exists but cannot be read is unknown; power that does not exist is off")
    void unreadPower() {
        assertThat(PowerReading.read(mac(Map.of()), NOW).unread()).containsExactly("power source", "low-power mode");
        PowerReading noMode = PowerReading.read(mac(Map.of("pmset -g batt", HostSource.Output.of(0, "'AC Power'"),
            "pmset -g", HostSource.Output.of(0, " sleep 1\n"))), NOW);
        assertThat(noMode.unread()).isEmpty();
        assertThat(noMode.lowPower()).isEqualTo("off");
        assertThat(noMode.thermal()).isEqualTo(HostKey.UNKNOWN);

        String profile = "powerprofilesctl get";
        assertThat(PowerReading.read(linux(Map.of(profile, HostSource.Output.of(0, "power-saver\n"))), NOW)
            .inLowPower()).isTrue();
        assertThat(PowerReading.read(linux(Map.of(profile, new HostSource.Output(1, "",
            "org.freedesktop.DBus.Error.ServiceUnknown: The name net.hadess.PowerProfiles was not provided\n"))), NOW)
            .lowPower()).isEqualTo("off");
        assertThat(PowerReading.read(linux(Map.of(profile, new HostSource.Output(1, "",
            "GDBus.Error:org.freedesktop.DBus.Error.AccessDenied\n"))), NOW).unread())
            .containsExactly("low-power mode");
        assertThat(PowerReading.read(linux(Map.of(profile, new HostSource.Output(HostSource.TIMED_OUT, "",
            "timed out"))), NOW).lowPower()).isEqualTo(HostKey.UNKNOWN);

        HostSource unreadMains = new Linux(Map.of(), Map.of("/sys/class/power_supply/AC/type", "Mains\n"),
            Map.of("/sys/class/power_supply", List.of("AC")));
        assertThat(PowerReading.read(unreadMains, NOW).power()).isEqualTo(HostKey.UNKNOWN);
        HostSource unplugged = new Linux(Map.of(), Map.of("/sys/class/power_supply/AC/type", "Mains\n",
            "/sys/class/power_supply/AC/online", "0\n"), Map.of("/sys/class/power_supply", List.of("AC")));
        assertThat(PowerReading.read(unplugged, NOW).onBattery()).isTrue();
        HostSource untyped = new Linux(Map.of(), Map.of(), Map.of("/sys/class/power_supply", List.of("ADP1")));
        assertThat(PowerReading.read(untyped, NOW).power()).isEqualTo(HostKey.UNKNOWN);
        HostSource onlineBeside = new Linux(Map.of(), Map.of("/sys/class/power_supply/AC/type", "Mains\n",
            "/sys/class/power_supply/AC/online", "1\n"), Map.of("/sys/class/power_supply", List.of("AC", "ADP1")));
        assertThat(PowerReading.read(onlineBeside, NOW).power()).isEqualTo("mains");
        HostSource usbUnplugged = new Linux(Map.of(), Map.of("/sys/class/power_supply/ucsi/type", "USB\n",
            "/sys/class/power_supply/ucsi/online", "0\n", "/sys/class/power_supply/BAT0/type", "Battery\n"),
            Map.of("/sys/class/power_supply", List.of("BAT0", "ucsi")));
        assertThat(PowerReading.read(usbUnplugged, NOW).onBattery()).isTrue();
        HostSource batteryAlone = new Linux(Map.of(), Map.of("/sys/class/power_supply/BAT0/type", "Battery\n",
            "/sys/class/power_supply/BAT0/status", "Discharging\n"),
            Map.of("/sys/class/power_supply", List.of("BAT0")));
        assertThat(PowerReading.read(batteryAlone, NOW).onBattery()).isTrue();
        HostSource charging = new Linux(Map.of(), Map.of("/sys/class/power_supply/BAT0/type", "Battery\n",
            "/sys/class/power_supply/BAT0/status", "Charging\n"), Map.of("/sys/class/power_supply", List.of("BAT0")));
        assertThat(PowerReading.read(charging, NOW).power()).isEqualTo("mains");
        HostSource mouse = new Linux(Map.of(), Map.of("/sys/class/power_supply/hid-mouse-battery/type", "Battery\n",
            "/sys/class/power_supply/hid-mouse-battery/scope", "Device\n",
            "/sys/class/power_supply/hid-mouse-battery/status", "Discharging\n"),
            Map.of("/sys/class/power_supply", List.of("hid-mouse-battery")));
        assertThat(PowerReading.read(mouse, NOW).power()).as("a wireless mouse's battery").isEqualTo("mains");
        HostSource unknownStatus = new Linux(Map.of(), Map.of("/sys/class/power_supply/BAT0/type", "Battery\n",
            "/sys/class/power_supply/BAT0/status", "Unknown\n"), Map.of("/sys/class/power_supply", List.of("BAT0")));
        assertThat(PowerReading.read(unknownStatus, NOW).power()).isEqualTo(HostKey.UNKNOWN);
        HostSource noStatus = new Linux(Map.of(), Map.of("/sys/class/power_supply/BAT0/type", "Battery\n"),
            Map.of("/sys/class/power_supply", List.of("BAT0")));
        assertThat(PowerReading.read(noStatus, NOW).power()).isEqualTo(HostKey.UNKNOWN);
        HostSource unlisted = new Linux(Map.of(), Map.of(), Map.of()) {
            @Override
            public Optional<List<String>> listing(final String path) {
                return Optional.empty();
            }
        };
        assertThat(PowerReading.read(unlisted, NOW).power()).isEqualTo(HostKey.UNKNOWN);
        assertThat(PowerReading.read(linux(Map.of(profile, new HostSource.Output(HostSource.NOT_STARTED, "",
            "error=13, Permission denied"))), NOW).lowPower()).isEqualTo(HostKey.UNKNOWN);
    }

    @Test
    @DisplayName("On Linux, a launch runs under systemd-inhibit where its probe succeeds; on macOS, caffeinate runs")
    void awake() {
        String probe = String.join(" ", Machine.Awake.probe());
        Machine.Awake inhibited = Machine.Awake.real(linux(Map.of(probe, HostSource.Output.of(0, ""))));
        assertThat(inhibited.prefix("core")).containsExactly("systemd-inhibit", "--what=sleep",
            "--who=soliscode-performance", "--why=a performance run of core", "--mode=block");
        try (Machine.Keeping keeping = inhibited.start()) {
            assertThat(keeping.inPlace()).isTrue();
        }
        Machine.Awake failing = Machine.Awake.real(linux(Map.of(probe, HostSource.Output.of(1, ""))));
        assertThat(failing.prefix("core")).isEmpty();
        assertThat(failing.start().inPlace()).isFalse();
        assertThat(Machine.Awake.real(new TestMachine.Stub("windows 11", Map.of(), Map.of())).prefix("core"))
            .isEmpty();
        assertThat(Machine.Awake.NONE.start().inPlace()).isFalse();
        assertThat(Machine.Awake.NONE.prefix("core")).isEmpty();
    }

    @Test
    @EnabledOnOs(OS.MAC)
    @DisplayName("On macOS, caffeinate keeps the machine awake until it is closed")
    void caffeinate() {
        Machine.Keeping keeping = Machine.Awake.real(HostSource.real()).start();
        assertThat(keeping.inPlace()).isTrue();
        Process caffeinate = keeping.process().orElseThrow();
        keeping.close();
        assertThat(caffeinate.onExit().join().isAlive()).isFalse();
        assertThat(Machine.real().host().os()).isEqualTo("macos");
        assertThat(Machine.real().loadAverage().getAsDouble()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("The power poll reads at its start, while it runs, and at its end")
    void powerPoll() {
        List<PowerReading> readings = new CopyOnWriteArrayList<>();
        try (PowerPoll poll = PowerPoll.start(TestMachine.quiet(), readings::add, Duration.ofMillis(5))) {
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (readings.size() < 3 && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            assertThat(poll).isNotNull();
        }
        assertThat(readings.size()).isGreaterThanOrEqualTo(4);
        assertThat(readings).allSatisfy(reading -> assertThat(reading.power()).isEqualTo("mains"));
        PowerPoll.NONE.close();
    }

    @Test
    @DisplayName("The host-key goal starts the plugin's runner, writes the key with its factors, and skips a module "
        + "without .performance")
    void hostKey() throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        HostKeyMojo.HostKeys keys = new HostKeyMojo.HostKeys("core", directory, directory.resolve("target"), log,
            Launcher.process(), java, TestMachine.host("'AC Power'"));
        keys.write(List.of("-XX:+UseSerialGC"), Map.of("idle", "spin"), Optional.empty());
        assertThat(lines).containsExactly("INFO soliscode-performance: core: no .performance file, so the gate does "
            + "not run on this module");

        Files.createFile(directory.resolve(ModuleRun.MARKER));
        keys.write(List.of("-XX:+UseSerialGC"), Map.of("idle", "spin"), Optional.empty());

        Path file = directory.resolve("target/soliscode-performance/" + HostKeyMojo.FILE);
        String json = Files.readString(file);
        assertThat(json).contains("\"jvm.gc\" : \"serial\"").contains("\"jvm.options\" : \"-XX:+UseSerialGC\"")
            .contains("\"project.idle\" : \"spin\"").contains("\"cpu.model\" : \"Test CPU\"")
            .contains("\"jvm.version\" : \"" + System.getProperty("java.version") + "\"");
        assertThat(lines)
            .anyMatch(line -> line.startsWith("INFO soliscode-performance: core: host key arm64-test-cpu-"));
        assertThat(lines.getLast()).isEqualTo("INFO soliscode-performance: core: written to " + file);

        HostKeyMojo.HostKeys failing = new HostKeyMojo.HostKeys("core", directory, directory.resolve("target"), log,
            (command, out) -> 1, java, TestMachine.host("'AC Power'"));
        assertThatThrownBy(() -> failing.write(List.of(), Map.of(), Optional.empty()))
            .isInstanceOf(RunFailureException.class).hasMessageContaining("could not describe its JVM (exit 1)");
    }

    @Test
    @DisplayName("The runner's jar is found whether its class loader names the jar or the jar's root")
    void runnerJarLocation() {
        Path jar = Path.of("/m2/with space/api.jar");
        assertThat(HostKeyMojo.HostKeys.file(jar.toUri())).isEqualTo(jar);
        assertThat(HostKeyMojo.HostKeys.file(URI.create("jar:" + jar.toUri() + "!/"))).isEqualTo(jar);
        assertThat(HostKeyMojo.HostKeys.file(URI.create("jar:" + jar.toUri()))).isEqualTo(jar);
    }

    private static PowerReading power(final long millis, final String source) {
        return new PowerReading(Instant.ofEpochMilli(millis), source, "off", "none", "nominal");
    }

    private static HostSource linux(final Map<String, HostSource.Output> commands) {
        return new Linux(commands, Map.of(), Map.of());
    }

    private static HostSource mac(final Map<String, HostSource.Output> commands) {
        return new Linux(commands, Map.of(), Map.of()) {
            @Override
            public String os() {
                return "macos";
            }
        };
    }

    /// A Linux host of fixed outputs, with their exit codes.
    private static class Linux implements HostSource {

        private final Map<String, Output> commands;
        private final Map<String, String> files;
        private final Map<String, List<String>> directories;

        Linux(final Map<String, Output> outputs, final Map<String, String> contents,
              final Map<String, List<String>> entries) {
            this.commands = outputs;
            this.files = contents;
            this.directories = entries;
        }

        @Override
        public String os() {
            return "linux";
        }

        @Override
        public String arch() {
            return "x86_64";
        }

        @Override
        public Optional<Output> command(final String... command) {
            return Optional.ofNullable(commands.get(String.join(" ", command)));
        }

        @Override
        public Optional<String> file(final String path) {
            return Optional.ofNullable(files.get(path));
        }

        @Override
        public List<String> directory(final String path) {
            return directories.getOrDefault(path, List.of());
        }
    }
}
