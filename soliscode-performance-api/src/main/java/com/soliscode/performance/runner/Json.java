/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/// A small JSON writer, so that the API jar needs no JSON library on a module's test class path (design.md,
/// section 5.1). It writes maps (in their own order), collections, strings, numbers, booleans, enums and optionals; an
/// empty optional and a number that is not finite are written as `null`.
final class Json {

    private Json() {
    }

    static String write(final Object value) {
        StringBuilder out = new StringBuilder();
        append(out, value);
        return out.append('\n').toString();
    }

    private static void append(final StringBuilder out, final Object value) {
        switch (value) {
            case Optional<?> optional -> appendOptional(out, optional);
            case Map<?, ?> map -> appendMap(out, map);
            case Collection<?> collection -> appendCollection(out, collection);
            case Double number -> appendNumber(out, number);
            case Float number -> appendNumber(out, number.doubleValue());
            case Number number -> out.append(number);
            case Boolean bool -> out.append(bool);
            case Enum<?> constant -> appendString(out, constant.name());
            default -> appendString(out, value.toString());
        }
    }

    private static void appendOptional(final StringBuilder out, final Optional<?> optional) {
        if (optional.isPresent()) {
            append(out, optional.get());
        } else {
            out.append("null");
        }
    }

    private static void appendNumber(final StringBuilder out, final double number) {
        if (Double.isFinite(number)) {
            out.append(number);
        } else {
            out.append("null");
        }
    }

    private static void appendMap(final StringBuilder out, final Map<?, ?> map) {
        out.append('{');
        Iterator<? extends Map.Entry<?, ?>> entries = map.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<?, ?> entry = entries.next();
            appendString(out, String.valueOf(entry.getKey()));
            out.append(':');
            append(out, entry.getValue());
            if (entries.hasNext()) {
                out.append(',');
            }
        }
        out.append('}');
    }

    private static void appendCollection(final StringBuilder out, final Collection<?> collection) {
        out.append('[');
        Iterator<?> items = collection.iterator();
        while (items.hasNext()) {
            append(out, items.next());
            if (items.hasNext()) {
                out.append(',');
            }
        }
        out.append(']');
    }

    private static void appendString(final StringBuilder out, final String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> appendCharacter(out, c);
            }
        }
        out.append('"');
    }

    private static void appendCharacter(final StringBuilder out, final char c) {
        if (c < 0x20) {
            out.append(String.format("\\u%04x", (int) c));
        } else {
            out.append(c);
        }
    }
}
