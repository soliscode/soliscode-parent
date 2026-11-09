// The gate guard refused the second compilerArgs list appended to default-compile, the one change this project makes (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The ErrorProne gate's execution default-compile repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated compilerArgs'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('compile (default-compile)') : 'the gate ran'
assert !log.contains('ReferenceEquality') : 'the compiler ran'
assert log.contains('BUILD FAILURE')
