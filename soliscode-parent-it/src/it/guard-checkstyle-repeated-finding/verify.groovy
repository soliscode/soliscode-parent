// The gate guard refused the skip appended to the Checkstyle gate's execution, the one change this project makes (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The Checkstyle gate's execution soliscode-checkstyle repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated skip'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('check (soliscode-checkstyle)') : 'the gate ran'
assert !log.contains('AvoidStarImport') : 'Checkstyle ran'
assert log.contains('BUILD FAILURE')
