/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.soliscode.performance.MetricKind;

import static org.assertj.core.api.Assertions.assertThat;

class JsonTest {

    @Test
    @DisplayName("Maps keep their order, and each value is written as JSON")
    void writesValues() {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("b", 1);
        value.put("a", List.of(1.5, true, "x", MetricKind.TIME));
        value.put("empty", Optional.empty());
        value.put("present", Optional.of(2L));
        value.put("nan", Double.NaN);
        value.put("infinite", Float.POSITIVE_INFINITY);
        value.put("float", 0.5f);
        value.put("nested", Map.of());

        assertThat(Json.write(value)).isEqualTo("{\"b\":1,\"a\":[1.5,true,\"x\",\"TIME\"],\"empty\":null,"
            + "\"present\":2,\"nan\":null,\"infinite\":null,\"float\":0.5,\"nested\":{}}\n");
    }

    @Test
    @DisplayName("Strings are escaped")
    void escapesStrings() {
        String control = String.valueOf((char) 1);

        assertThat(Json.write("q\" b\\ n\n r\r t\t " + control + " é"))
            .isEqualTo("\"q\\\" b\\\\ n\\n r\\r t\\t \\u0001 é\"\n");
    }
}
