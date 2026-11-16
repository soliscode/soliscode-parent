package jakarta.inject;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** A stand-in for Jakarta's {@code @Inject}, which ArchUnit knows by its name. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Inject {
}
