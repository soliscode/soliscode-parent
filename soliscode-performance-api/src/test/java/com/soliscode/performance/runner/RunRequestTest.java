/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class RunRequestTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("A request is read back as it was written, its JVM options in order")
    void roundTrip() throws IOException {
        List<String> options = IntStream.range(0, 12).mapToObj(i -> "-Dopt" + i + "=a b=c").toList();
        RunRequest request = new RunRequest("a.jar:b.jar", Optional.of("^x\\.y$"), Map.of("forks", "1"),
            Map.of("mode", "avgt"), options, List.of("/m/target/test-classes", "/m/target/classes"));
        Path file = directory.resolve(RunnerFiles.REQUEST);

        request.store(file);

        assertThat(RunRequest.load(file)).isEqualTo(request);
    }

    @Test
    @DisplayName("A request without an include reads back without one")
    void noInclude() throws IOException {
        RunRequest request = new RunRequest("", Optional.empty(), Map.of(), Map.of(), List.of(), List.of());
        Path file = directory.resolve(RunnerFiles.REQUEST);

        request.store(file);

        assertThat(RunRequest.load(file).include()).isEmpty();
    }
}
