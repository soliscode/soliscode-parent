// The gate guard refused the ErrorProne version, the one change this project makes.
def log = new File(basedir, 'build.log').text

assert log.contains("The ErrorProne gate's execution default-compile was changed") : 'the guard did not refuse error-prone.version'
assert log.contains('error_prone_core 2.52.0') : "the guard's message does not name the parent's ErrorProne"
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('maven-compiler-plugin:3.16.0:compile') : 'the compiler ran'
assert log.contains('BUILD FAILURE')
