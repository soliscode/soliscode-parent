// The gate guard refused the phase (#48).
def log = new File(basedir, 'build.log').text

assert log.contains("The mutation gate's execution soliscode-mutation was moved out of its phase") : 'the guard did not refuse the phase'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-mutation) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
