// The guard allowed what this project sets, and every gate ran and passed, the coverage check on real data.
def log = new File(basedir, 'build.log').text

assert log.contains('--- enforcer:3.7.0:enforce (soliscode-guard-error-prone) @ guard-allowed ---') : 'the guard did not run'
assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run'
assert log.contains('Tests run: 1, Failures: 0') : 'the test did not run'
// Added in #17: the architecture gate ran its eight rules, past Surefire's plugin-level settings for this project's tests
assert log.contains('--- surefire:3.6.1:test (soliscode-architecture) @ guard-allowed ---') : 'the architecture gate did not run'
assert log.contains('Tests run: 8, Failures: 0, Errors: 0, Skipped: 0') : 'the architecture gate did not run its eight rules'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
// Added in #18: a check execution of this project's own, with a stricter method rule, ran beside the gate's and passed
assert log.contains('--- jacoco:0.8.16:check (stricter-method-rule) @ guard-allowed ---') : 'the own check execution did not run'
assert log.count('All coverage checks have been met.') == 2 : 'the gate and the own execution did not both pass'
assert new File(basedir, 'target/jacoco.exec').exists() : 'the tests ran without the JaCoCo agent'
assert new File(basedir, 'target/reports/apidocs/index.html').exists() : 'Javadoc did not run'
// Added in #53: a second build, of a processor list of this project's own. Each build's part is checked by itself, since
// the mutation gate's forked lifecycle runs the guard a second time in the first
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "${parts.size()} builds, not 2"
for (part in parts) {
    assert part.contains('--- enforcer:3.7.0:enforce (soliscode-guard-error-prone) @ guard-allowed ---') :
        'the ErrorProne guard did not run in both builds'
    assert part.contains('BUILD SUCCESS') : 'one of the two builds failed'
}
// The invoker fails a project whose script returns anything but true or nothing
return true
