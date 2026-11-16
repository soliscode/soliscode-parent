// The gate guard refused another version of the rules jar and of ArchUnit, one message each (#17).
def log = new File(basedir, 'build.log').text

assert log.contains("The architecture gate's rules were changed by this project's dependencies: soliscode-parent adds soliscode-architecture ") : 'the guard did not refuse the rules jar version'
assert !log.contains('soliscode-architecture \\Q') : 'the guard message prints a regular expression'
assert log.contains("The architecture gate's engine was changed by this project's dependencies") : 'the guard did not refuse archunit-junit5 1.4.1'
assert log.contains("The architecture gate's engine was changed by this project's dependency management") : 'the guard did not refuse archunit.version'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-architecture) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
