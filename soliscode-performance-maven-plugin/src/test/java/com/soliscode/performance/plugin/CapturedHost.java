/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// A host read from captured outputs, `src/test/resources/host/<platform>/`: its `index.properties` names, for each
/// command, file and directory the readers read, the file that holds what it printed or held (R-64, design.md 12.4).
/// A command, file or directory the index does not name is missing on the host.
final class CapturedHost implements HostSource {

    /// The first line of each output written by hand, not captured (the user's decision on #27).
    static final String WRITTEN = "## written by hand, not captured (#27)";

    private final String platform;
    private final Map<String, String> index = new HashMap<>();

    /// Reads the platform's index: each line but comments `<command, file or dir> = <value>`, split at its last
    /// ` = `, since a command may hold a `=` (`lscpu -p=core,socket`).
    CapturedHost(final String hostPlatform) {
        this.platform = hostPlatform;
        try (InputStream in = resource("index.properties")) {
            for (final String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                int equals = line.lastIndexOf(" =");
                if (!line.startsWith("#") && equals > 0) {
                    index.put(line.substring(0, equals).strip(), line.substring(equals + 2).strip());
                }
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String os() {
        return platform.substring(0, platform.indexOf('-'));
    }

    @Override
    public String arch() {
        return platform.endsWith("arm64") ? "aarch64" : "x86_64";
    }

    @Override
    public Optional<Output> command(final String... command) {
        return Optional.ofNullable(index.get(String.join(" ", command))).map(value -> {
            String[] parts = value.split(" ");
            return parts.length == 3 && "exit".equals(parts[0]) ? Output.of(Integer.parseInt(parts[1]), read(parts[2]))
                : Output.of(0, read(value));
        });
    }

    @Override
    public Optional<String> file(final String path) {
        return Optional.ofNullable(index.get("file " + path)).map(this::read);
    }

    @Override
    public List<String> directory(final String path) {
        return Optional.ofNullable(index.get("dir " + path)).map(String::strip)
            .filter(entries -> !entries.isEmpty()).map(entries -> Arrays.stream(entries.split(" ")).sorted().toList())
            .orElse(List.of());
    }

    private String read(final String file) {
        try (InputStream in = resource(file)) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            // a file written by hand says so in its first line, which no command printed
            return text.startsWith(WRITTEN) ? text.substring(text.indexOf('\n') + 1) : text;
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private InputStream resource(final String file) throws IOException {
        InputStream in = CapturedHost.class.getResourceAsStream("/host/" + platform + "/" + file);
        if (in == null) {
            throw new IOException("no captured output host/" + platform + "/" + file);
        }
        return in;
    }
}
