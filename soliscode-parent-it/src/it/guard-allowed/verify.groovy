// The guard allowed what this project sets, and every gate ran and passed, the coverage check on real data.
def log = new File(basedir, 'build.log').text

assert log.contains('--- enforcer:3.7.0:enforce (soliscode-guard-error-prone) @ guard-allowed ---') : 'the guard did not run'
assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run'
assert log.contains('Tests run: 1, Failures: 0') : 'the test did not run'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
assert new File(basedir, 'target/jacoco.exec').exists() : 'the tests ran without the JaCoCo agent'
assert new File(basedir, 'target/reports/apidocs/index.html').exists() : 'Javadoc did not run'
assert log.contains('BUILD SUCCESS')
