// The gate guard refused this project's rules in the coverage check's execution (#18), before the tests ran.
def log = new File(basedir, 'build.log').text

assert log.contains("The coverage gate's execution soliscode-coverage-check was changed by this project's configuration of jacoco-maven-plugin") : 'the guard did not refuse the rules list without the method rule'
assert !log.contains('repeats a setting') : 'the rules were taken for a repeated setting'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('Tests run:') : 'the tests ran'
assert !log.contains('(soliscode-coverage-check)') : 'the coverage check ran'
assert log.contains('BUILD FAILURE')
