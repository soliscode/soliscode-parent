package com.soliscode.it;

import java.io.PrintStream;

/** Writes to the standard output, as only ArchUnit sees: through a variable. */
public class Report {

    /**
     * Prints a line.
     *
     * @param line the line
     */
    public void print(final String line) {
        PrintStream out = System.out;
        out.println(line);
    }
}
