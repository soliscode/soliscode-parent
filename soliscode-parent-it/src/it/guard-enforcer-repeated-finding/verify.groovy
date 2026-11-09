// The gate guard refused the skip appended to the enforcer gate's execution, the one change this project makes, before the gate ran (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The enforcer gate's execution soliscode-enforcer repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated skip'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('enforce (soliscode-enforcer)') : 'the gate ran'
assert !log.contains('Skipping Rule Enforcement') : 'the enforcer gate ran, and skipped itself'
assert log.contains('BUILD FAILURE')
