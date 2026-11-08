// The gate guard refused the moved phase, the one change this project makes.
def log = new File(basedir, 'build.log').text

assert log.contains("The Checkstyle gate's execution soliscode-checkstyle was moved out of its phase") : 'the guard did not refuse the phase'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('Checkstyle violations') : 'Checkstyle ran'
assert log.contains('BUILD FAILURE')
