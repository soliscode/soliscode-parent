/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.Optional;

/// The process table on macOS, through the Foreign Function API (design.md, sections 8.2 and 12.4): each processor's
/// ticks from `host_processor_info(PROCESSOR_CPU_LOAD_INFO)`, `user system idle nice`, 32-bit and at 100 Hz; and a
/// process's `ri_user_time + ri_system_time` and `ri_child_user_time + ri_child_system_time` from libproc's
/// `proc_pid_rusage(RUSAGE_INFO_V2)`, in Mach time units converted with `mach_timebase_info`. The runner's JVM is
/// started with `--enable-native-access=ALL-UNNAMED` for them.
final class MacProcessTable implements ProcessTable {

    /// `PROCESSOR_CPU_LOAD_INFO`.
    private static final int CPU_LOAD_INFO = 2;

    /// `CPU_STATE_MAX`: `user`, `system`, `idle`, `nice`.
    private static final int STATES = 4;

    private static final int IDLE = 2;

    /// `RUSAGE_INFO_V2`.
    private static final int RUSAGE_V2 = 2;

    /// The size of `struct rusage_info_v2`, and its fields' offsets: after `ri_uuid[16]`, eleven `uint64_t`s to
    /// `ri_child_user_time`.
    private static final long RUSAGE_SIZE = 256;

    private static final long USER = 16;

    private static final long SYSTEM = 24;

    private static final long CHILD_USER = 96;

    private static final long CHILD_SYSTEM = 104;

    /// macOS's tick rate, `CLK_TCK`, which #27 confirmed on this project's machine (design.md, 12.4).
    private static final double TICKS = 100;

    private final MethodHandle hostProcessorInfo;
    private final MethodHandle vmDeallocate;
    private final MethodHandle pidRusage;
    private final int host;
    private final int task;
    private final long numerator;
    private final long denominator;

    MacProcessTable() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup lookup = linker.defaultLookup();
        this.hostProcessorInfo = handle(linker, lookup, "host_processor_info", FunctionDescriptor.of(
            ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS,
            ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        this.vmDeallocate = handle(linker, lookup, "vm_deallocate", FunctionDescriptor.of(ValueLayout.JAVA_INT,
            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG));
        this.pidRusage = handle(linker, lookup, "proc_pid_rusage", FunctionDescriptor.of(ValueLayout.JAVA_INT,
            ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
        MethodHandle hostSelf = handle(linker, lookup, "mach_host_self", FunctionDescriptor.of(ValueLayout.JAVA_INT));
        MethodHandle timebase = handle(linker, lookup, "mach_timebase_info",
            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
        this.task = lookup.find("mach_task_self_").orElseThrow().reinterpret(Integer.BYTES)
            .get(ValueLayout.JAVA_INT, 0);
        try (Arena arena = Arena.ofConfined()) {
            this.host = (int) hostSelf.invokeExact();
            MemorySegment info = arena.allocate(2L * Integer.BYTES);
            int status = (int) timebase.invokeExact(info);
            this.numerator = Integer.toUnsignedLong(info.get(ValueLayout.JAVA_INT, 0));
            this.denominator = Integer.toUnsignedLong(info.get(ValueLayout.JAVA_INT, Integer.BYTES));
            if (status != 0 || numerator == 0 || denominator == 0) {
                throw new IllegalStateException("mach_timebase_info failed: " + status);
            }
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException("the Mach calls failed", e);
        }
    }

    @Override
    public long[][] counters() throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment count = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment info = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment infoCount = arena.allocate(ValueLayout.JAVA_INT);
            int status = (int) hostProcessorInfo.invokeExact(host, CPU_LOAD_INFO, count, info, infoCount);
            requireZero(status, "host_processor_info");
            int processors = count.get(ValueLayout.JAVA_INT, 0);
            long bytes = Integer.toUnsignedLong(infoCount.get(ValueLayout.JAVA_INT, 0)) * Integer.BYTES;
            MemorySegment ticks = info.get(ValueLayout.ADDRESS, 0).reinterpret(bytes);
            long[][] counters = new long[processors][STATES];
            int freed;
            try {
                requireSize(processors, bytes);
                for (int cpu = 0; cpu < processors; cpu++) {
                    for (int state = 0; state < STATES; state++) {
                        counters[cpu][state] = Integer.toUnsignedLong(ticks.getAtIndex(ValueLayout.JAVA_INT,
                            (long) cpu * STATES + state));
                    }
                }
            } finally {
                // the array is returned to the kernel whether or not it was read
                freed = (int) vmDeallocate.invokeExact(task, ticks.address(), bytes);
            }
            requireZero(freed, "vm_deallocate");
            return counters;
        } catch (final IOException | RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IOException("host_processor_info failed: " + e, e);
        }
    }

    @Override
    public int counterBits() {
        return Integer.SIZE;
    }

    @Override
    public boolean busy(final int counter) {
        return counter != IDLE;
    }

    @Override
    public double tickRate() {
        return TICKS;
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
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment usage = arena.allocate(RUSAGE_SIZE);
            int status = (int) pidRusage.invokeExact(Math.toIntExact(pid), RUSAGE_V2, usage);
            if (status != 0) {
                return Optional.empty();
            }
            return Optional.of(new Totals(nanos(usage.get(ValueLayout.JAVA_LONG, USER))
                + nanos(usage.get(ValueLayout.JAVA_LONG, SYSTEM)), nanos(usage.get(ValueLayout.JAVA_LONG, CHILD_USER))
                + nanos(usage.get(ValueLayout.JAVA_LONG, CHILD_SYSTEM))));
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            return Optional.empty();
        }
    }

    /// Mach time units to nanoseconds: `numer / denom` each (125/3 on Apple silicon, 1/1 on Intel).
    private long nanos(final long machUnits) {
        return Math.multiplyHigh(machUnits, numerator) == 0 ? machUnits * numerator / denominator
            : machUnits / denominator * numerator;
    }

    private static void requireZero(final int status, final String call) throws IOException {
        if (status != 0) {
            throw new IOException(call + " failed: " + status);
        }
    }

    /// The array `host_processor_info` returns holds each processor's four ticks, or it is not read.
    private static void requireSize(final int processors, final long bytes) throws IOException {
        if ((long) processors * STATES * Integer.BYTES != bytes) {
            throw new IOException("host_processor_info returned " + processors + " processors in " + bytes + " bytes");
        }
    }

    private static MethodHandle handle(final Linker linker, final SymbolLookup lookup, final String name,
                                       final FunctionDescriptor descriptor) {
        return linker.downcallHandle(lookup.find(name).orElseThrow(() -> new IllegalStateException(
            "no native symbol " + name)), descriptor);
    }
}
