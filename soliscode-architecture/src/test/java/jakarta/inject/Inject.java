/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package jakarta.inject;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** A stand-in for Jakarta's {@code @Inject}, which ArchUnit knows by its name. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Inject {
}
