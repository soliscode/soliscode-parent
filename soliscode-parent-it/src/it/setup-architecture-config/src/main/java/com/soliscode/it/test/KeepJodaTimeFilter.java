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
        boolean keep = !descriptor.getUniqueId().toString().contains("[engine:archunit]")
            || !descriptor.isTest() || descriptor.getDisplayName().equals("noJodaTime");
        return FilterResult.includedIf(keep);
    }
}
