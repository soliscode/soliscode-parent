// The gate guard refused the repeated failIfNoTests in the architecture gate's execution (#17).
def log = new File(basedir, 'build.log').text

assert log.contains("The architecture gate's execution soliscode-architecture repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeat'
assert !log.contains("The architecture gate's execution soliscode-architecture was changed") : 'the repeat was refused as a change, not a repeat'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-architecture) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
