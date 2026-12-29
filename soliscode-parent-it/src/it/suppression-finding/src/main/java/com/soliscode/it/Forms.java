/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/** Forms. */
public final class Forms {
    private static final String PATTERN = "DM_EXIT";

    private Forms() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = "why")
    public static void named() { }

    /** Does nothing. */
    @SuppressFBWarnings(justification = "why", value = {"REDOS", "ESync_EMPTY_SYNC", "RpC_REPEATED_CONDITIONAL_TEST"})
    public static void several() { }

    /** Does nothing. */
    @SuppressFBWarnings
    public static void bare() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT")
    public static void noJustification() { }

    /** Does nothing. */
    @SuppressFBWarnings(justification = "why")
    public static void noValue() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = " ")
    public static void blankJustification() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "", justification = "why")
    public static void emptyValue() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = {}, justification = "why")
    public static void emptyArray() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = {"DM_EXIT", ""}, justification = "why")
    public static void oneEmpty() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "D", justification = "why")
    public static void prefix() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "MT_CORRECTNESS", justification = "why")
    public static void category() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "STYLE", justification = "why")
    public static void plainCategory() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = PATTERN, justification = "why")
    public static void constant() { }

    /** Does nothing. */
    @SuppressFBWarnings("DM_EXIT")
    public static void shorthand() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", matchType = edu.umd.cs.findbugs.annotations.SuppressMatchType.EXACT, justification = "w")
    public static void regex() { }

    /** Does nothing. */
    @edu.umd.cs.findbugs.annotations.SuppressFBWarnings
    public static void qualified() { }

    /** Does nothing. */
    @edu.umd.cs.findbugs.annotations.SuppressWarnings
    public static void other() { }

    /** Does nothing. */
    @OwnSuppressWarnings
    public static void own() { }

    /** Does nothing. */
    @SuppressWarnings("unused")
    public static void javas() { }

    /** Does nothing. */
    @java.lang.SuppressWarnings("unused")
    public static void javasQualified() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = "\t")
    public static void blankEscape() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = "\u0020\040")
    public static void blankCodes() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = "\"why\"")
    public static void quoted() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = false ? "why" : "")
    public static void computed() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "DM_EXIT", justification = "a reason " + "in two parts")
    public static void joined() { }

    /** Does nothing. */
    @SuppressFBWarnings(value = "USELESS_STRING", justification = "why")
    public static void abbreviation() { }
}
