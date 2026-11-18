package com.soliscode.performance.runner;

/// The names the runner and the plugin share: the files in the run's raw directory, and the runner's exit codes.
public final class RunnerFiles {

    /// The request the plugin writes for the runner, a properties file ([RunRequest]).
    public static final String REQUEST = "request.properties";

    /// What the runner declares about the run: each case's settings, limits and JVM options, and its own JVM.
    public static final String DECLARATIONS = "declarations.json";

    /// The runner's error message, written when it exits with [#EXIT_CONFIGURATION] or [#EXIT_FAILURE].
    public static final String ERROR = "error.txt";

    /// The runner's own output, which the plugin redirects here.
    public static final String RUNNER_LOG = "runner.log";

    /// The exit code of a run that measured every case.
    public static final int EXIT_MEASURED = 0;

    /// The exit code of a run that failed while measuring: a benchmark or a scenario failed.
    public static final int EXIT_FAILURE = 1;

    /// The exit code of a run refused for its configuration, before anything was measured.
    public static final int EXIT_CONFIGURATION = 2;

    private RunnerFiles() {
    }
}
