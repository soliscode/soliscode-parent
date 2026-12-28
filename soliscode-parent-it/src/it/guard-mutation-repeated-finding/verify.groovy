// The gate guard refused the repeated threshold (#48).
def log = new File(basedir, 'build.log').text

assert log.contains("The mutation gate's execution soliscode-mutation repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated threshold'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-mutation) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
