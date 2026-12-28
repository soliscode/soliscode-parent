// The gate guard refused a plugin dependency (#48).
def log = new File(basedir, 'build.log').text

assert log.contains("The mutation gate's plugin dependencies were changed") : 'the guard did not refuse a plugin dependency'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-mutation) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
