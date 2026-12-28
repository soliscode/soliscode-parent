// The gate guard refused another version of the plugin (#48).
def log = new File(basedir, 'build.log').text

assert log.contains("The mutation gate's plugin version was changed: soliscode-parent sets mutastic-maven-plugin") : 'the guard did not refuse another version of the plugin'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-mutation) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
