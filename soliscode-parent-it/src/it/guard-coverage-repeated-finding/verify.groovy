// The gate guard refused the second element in each of the coverage gate's executions, the changes this project makes, one message each (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The coverage gate's execution soliscode-coverage-check repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated haltOnFailure'
assert log.contains("The coverage gate's execution soliscode-prepare-agent repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated destFile'
assert log.contains("The coverage gate's execution soliscode-coverage-report repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated dataFile'
assert log.contains("The coverage gate's execution soliscode-coverage-minimum repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated skip'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-coverage-check)') : 'the gate ran'
assert !log.contains('(soliscode-coverage-minimum)') : 'the minimum ran'
assert !log.contains('Coverage checks have not been met') : 'the coverage check ran'
assert log.contains('BUILD FAILURE')
