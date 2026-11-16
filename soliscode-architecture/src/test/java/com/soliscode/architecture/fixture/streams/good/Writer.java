package com.soliscode.architecture.fixture.streams.good;

import java.io.PrintStream;

/** Writes to the stream it is given. */
public class Writer {

    /**
     * Writes a line.
     *
     * @param out  where to
     * @param line the line
     */
    public void write(final PrintStream out, final String line) {
        out.println(line);
    }
}
