// The gate guard refused each module's moved setting, in each of the four builds, with its own message (#53). Each
// build's part is checked by itself, since a module can be in two of them, and each module's errors by themselves: what
// Maven prints after the module's "Failed to execute goal" line is the guard's message.
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
// for each build, in the order of invoker.properties: module: [the guard's execution, its message for each rule that
// fails: two for a plugin-level change, which the execution inherits]
def builds = [
    [
        'checkstyle': ['soliscode-guard-checkstyle',
            'execution soliscode-checkstyle has a setting soliscode-parent fixes there out of its place'],
        'checkstyle-test': ['soliscode-guard-checkstyle',
            'execution soliscode-checkstyle has a setting soliscode-parent fixes there out of its place'],
        'checkstyle-unknown': ['soliscode-guard-checkstyle',
            'execution soliscode-checkstyle has a setting soliscode-parent fixes there out of its place'],
        'checkstyle-self-closed': ['soliscode-guard-checkstyle',
            'execution soliscode-checkstyle has a setting soliscode-parent fixes there out of its place'],
        'javadoc': ['soliscode-guard',
            'execution soliscode-javadoc has a setting soliscode-parent fixes there out of its place'],
        'javadoc-options': ['soliscode-guard',
            'execution soliscode-javadoc was changed'],
        'javadoc-options-nested': ['soliscode-guard',
            'execution soliscode-javadoc was changed'],
        'error-prone': ['soliscode-guard-error-prone',
            'execution default-compile has a setting soliscode-parent fixes there out of its place'],
        'compiler-args': ['soliscode-guard-error-prone',
            'execution default-compile was changed'],
        'compiler-args-nested': ['soliscode-guard-error-prone',
            'execution default-compile was changed'],
        'processor-paths': ['soliscode-guard-error-prone',
            'execution default-compile was changed'],
        'processor-paths-nested': ['soliscode-guard-error-prone',
            'execution default-compile was changed'],
        'prepare-agent': ['soliscode-guard-coverage',
            'execution soliscode-prepare-agent has a setting soliscode-parent fixes there out of its place'],
        'coverage-report': ['soliscode-guard-coverage',
            'execution soliscode-coverage-report has a setting soliscode-parent fixes there out of its place'],
        'coverage-check': ['soliscode-guard-coverage',
            'execution soliscode-coverage-check has a setting soliscode-parent fixes there out of its place'],
        'coverage-minimum': ['soliscode-guard-coverage',
            'execution soliscode-coverage-minimum has a setting soliscode-parent fixes there out of its place'],
        'failsafe-plugin': ['soliscode-guard-coverage',
            "this project's Failsafe configuration: its argLine is missing, empty, given twice or inside another element",
            'execution soliscode-integration-test: its argLine is missing, empty, given twice or inside another element'],
        'failsafe-execution': ['soliscode-guard-coverage',
            'execution soliscode-integration-test: its argLine is missing, empty, given twice or inside another element'],
        'enforcer': ['soliscode-guard',
            'execution soliscode-enforcer has a setting soliscode-parent fixes there out of its place'],
        'license': ['soliscode-guard-license',
            'execution soliscode-license has a setting soliscode-parent fixes there out of its place'],
        'license-test': ['soliscode-guard-license',
            'execution soliscode-license has a setting soliscode-parent fixes there out of its place'],
        'license-shipped': ['soliscode-guard-license',
            'execution soliscode-license-shipped has a setting soliscode-parent fixes there out of its place'],
        'license-shipped-test': ['soliscode-guard-license',
            'execution soliscode-license-shipped has a setting soliscode-parent fixes there out of its place'],
        'architecture': ['soliscode-guard-architecture',
            'execution soliscode-architecture has a setting soliscode-parent fixes there out of its place'],
        'mutation': ['soliscode-guard-mutation',
            'execution soliscode-mutation has a setting soliscode-parent fixes there out of its place'],
        'mutation-minimum': ['soliscode-guard-mutation',
            'execution soliscode-mutation-minimum has a setting soliscode-parent fixes there out of its place'],
        'spotbugs': ['soliscode-guard-spotbugs',
            'execution soliscode-spotbugs has a setting soliscode-parent fixes there out of its place'],
        'dependency-analysis': ['soliscode-guard-dependency-analysis',
            'execution soliscode-dependency-analysis has a setting soliscode-parent fixes there out of its place'],
        'api-version': ['soliscode-guard-api-compatibility',
            'helper execution soliscode-api-version'],
        'api-unreleased': ['soliscode-guard-api-compatibility',
            'helper execution soliscode-api-unreleased'],
    ],
    [
        'iterate-enforcer': ['soliscode-guard-iterate',
            'execution soliscode-enforcer-iterate has a setting soliscode-parent fixes there out of its place'],
        'category': ['soliscode-guard-iterate',
            'execution soliscode-category has a setting soliscode-parent fixes there out of its place'],
    ],
    [
        'category': ['soliscode-guard-merge',
            'execution soliscode-category has a setting soliscode-parent fixes there out of its place'],
        'merge-since': ['soliscode-guard-merge',
            'fixes since, given once and not inside another element'],
    ],
    [
        'publish-plugin': ['soliscode-guard-publish',
            'fixes autoPublish false, waitForPublishCompletion false and waitUntil validated, each once and not inside another element, so',
            'waitUntil validated there, each once and not inside another element'],
        'publish-execution': ['soliscode-guard-publish',
            'waitUntil validated there, each once and not inside another element'],
    ],
]
assert parts.size() == builds.size() : "expected ${builds.size()} builds, got ${parts.size()}"
builds.eachWithIndex { modules, index ->
    def failures = parts[index].split(/\[ERROR\] Failed to execute goal /).drop(1)
    assert failures.size() == modules.size() : "build ${index + 1}: ${failures.size()} modules failed, not ${modules.size()}"
    modules.each { module, expected ->
        def failure = failures.find { it.contains(" on project ${module}:") }
        assert failure != null : "build ${index + 1}: ${module} passed"
        assert failure.contains("(${expected[0]}) on project ${module}:") : "build ${index + 1}: ${module} did not fail on ${expected[0]}"
        expected.drop(1).each { assert failure.contains(it) : "build ${index + 1}: no message for ${module}: ${it}" }
        assert failure.findAll(/Rule \d+: .* failed with message:/).size() == expected.size() - 1 : "build ${index + 1}: ${module} failed on other rules too"
    }
}
true
