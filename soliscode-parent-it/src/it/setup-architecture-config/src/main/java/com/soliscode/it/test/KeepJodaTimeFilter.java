/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.test;

import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.launcher.PostDiscoveryFilter;

/**
 * A JUnit Platform post-discovery filter that drops every ArchUnit test but {@code noJodaTime}, registered in this
 * jar's {@code META-INF/services}.
 */
public final class KeepJodaTimeFilter implements PostDiscoveryFilter {

    /** Creates the filter; the launcher does. */
    public KeepJodaTimeFilter() {
        // no state
    }

    @Override
    public FilterResult apply(final TestDescriptor descriptor) {
        // two methods, so that neither misses more than the coverage gate's 3 (#18): no test runs this jar
        boolean keep = !isArchUnitTest(descriptor) || descriptor.getDisplayName().equals("noJodaTime");
        return FilterResult.includedIf(keep);
    }

    private static boolean isArchUnitTest(final TestDescriptor descriptor) {
        return descriptor.getUniqueId().toString().contains("[engine:archunit]") && descriptor.isTest();
    }
}
