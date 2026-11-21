/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/// The process table on Linux, from `/proc` (design.md, section 12.4): each processor's `cpuN` line of `/proc/stat`,
/// whose busy counters are `user`, `nice`, `system`, `irq`, `softirq` and `steal`; and a process's `utime + stime`
/// and `cutime + cstime` from `/proc/<pid>/stat`, in clock ticks of `sysconf(_SC_CLK_TCK)`.
final class LinuxProcessTable implements ProcessTable {

    /// The counters of a `cpuN` line kept: `user nice system idle iowait irq softirq steal`.
    private static final int COUNTERS = 8;

    private static final boolean[] BUSY = {true, true, true, false, false, true, true, true};

    /// `_SC_CLK_TCK` in glibc and musl.
    private static final int SC_CLK_TCK = 2;

    /// The first field after the command's `)` in `/proc/<pid>/stat` is field 3, `state`; `utime` is field 14.
    private static final int UTIME = 14 - 3;

    private static final double NANOS = 1e9;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final Path proc;
    private final double ticks;

    LinuxProcessTable(final Path procDirectory, final double tickRate) {
        this.proc = procDirectory;
        this.ticks = tickRate;
    }

    /// The table of this machine's `/proc`, its tick rate from `sysconf`.
    static LinuxProcessTable real() {
        Linker linker = Linker.nativeLinker();
        MethodHandle sysconf = linker.downcallHandle(linker.defaultLookup().find("sysconf").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT));
        try {
            long rate = (long) sysconf.invokeExact(SC_CLK_TCK);
            if (rate <= 0) {
                throw new IllegalStateException("sysconf(_SC_CLK_TCK) returned " + rate);
            }
            return new LinuxProcessTable(Path.of("/proc"), rate);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException("sysconf(_SC_CLK_TCK) failed", e);
        }
    }

    @Override
    public long[][] counters() throws IOException {
        List<long[]> processors = new ArrayList<>();
        for (final String line : Files.readAllLines(proc.resolve("stat"), StandardCharsets.UTF_8)) {
            if (line.matches("cpu\\d+\\s.*")) {
                String[] fields = WHITESPACE.split(line.strip(), -1);
                long[] counters = new long[COUNTERS];
                for (int i = 0; i < COUNTERS && i + 1 < fields.length; i++) {
                    counters[i] = parse(fields[i + 1], line);
                }
                processors.add(counters);
            }
        }
        if (processors.isEmpty()) {
            throw new IOException(proc.resolve("stat") + " has no cpuN line");
        }
        return processors.toArray(long[][]::new);
    }

    @Override
    public int counterBits() {
        return Long.SIZE;
    }

    @Override
    public boolean busy(final int counter) {
        return BUSY[counter];
    }

    @Override
    public double tickRate() {
        return ticks;
    }

    @Override
    public long self() {
        return ProcessHandle.current().pid();
    }

    @Override
    public List<Long> descendants() {
        return ProcessHandle.current().descendants().map(ProcessHandle::pid).sorted().toList();
    }

    @Override
    public Optional<Totals> totals(final long pid) {
        try {
            return Optional.of(totals(Files.readString(proc.resolve(pid + "/stat"), StandardCharsets.UTF_8)));
        } catch (final IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /// Reads a process's totals from its `stat` line, after the last `)`, since its command's name may hold one.
    Totals totals(final String stat) throws IOException {
        int close = stat.lastIndexOf(')');
        String[] fields = WHITESPACE.split(stat.substring(close + 1).strip(), -1);
        if (close < 0 || fields.length <= UTIME + 3) {
            throw new IOException("not a /proc/<pid>/stat line: " + stat);
        }
        long own = parse(fields[UTIME], stat) + parse(fields[UTIME + 1], stat);
        long reaped = parse(fields[UTIME + 2], stat) + parse(fields[UTIME + 3], stat);
        return new Totals(nanos(own), nanos(reaped));
    }

    private long nanos(final long clockTicks) {
        return Math.round(clockTicks * NANOS / ticks);
    }

    private static long parse(final String field, final String line) throws IOException {
        try {
            return Long.parseLong(field);
        } catch (final NumberFormatException e) {
            throw new IOException("not a counter, " + field + ", in " + line, e);
        }
    }
}
