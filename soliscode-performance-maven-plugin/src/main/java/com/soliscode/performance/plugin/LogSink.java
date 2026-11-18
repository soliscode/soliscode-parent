package com.soliscode.performance.plugin;

/// Where a run writes its log lines: Maven's log in a goal, a list in a test.
interface LogSink {

    void info(String line);

    void warn(String line);
}
