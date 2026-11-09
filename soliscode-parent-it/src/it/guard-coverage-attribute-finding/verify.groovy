// The gate guard refused the forkCount of 0 and the plain argLine, each with an attribute, the changes this project
// makes (#10).
def log = new File(basedir, 'build.log').text

assert log.contains('The coverage gate was changed by this project\'s Surefire configuration') : 'the guard did not refuse forkCount or argLine with an attribute'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(default-test)') : 'the tests ran'
assert !log.contains('(soliscode-coverage-check)') : 'the coverage check ran'
assert log.contains('BUILD FAILURE')
