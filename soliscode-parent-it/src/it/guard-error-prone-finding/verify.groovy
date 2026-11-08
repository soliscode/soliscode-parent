// The gate guard failed the build, with each change this project makes to ErrorProne, before compiling.
def log = new File(basedir, 'build.log').text

assert log.contains("The ErrorProne gate's execution default-compile was changed") : 'the guard did not refuse -nowarn'
assert log.contains("A property set in this project's POM properties changes the ErrorProne gate") : 'the guard did not refuse maven.compiler.compilerId'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('maven-compiler-plugin:3.16.0:compile') : 'the compiler ran'
assert log.contains('BUILD FAILURE')
