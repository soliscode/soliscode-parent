// The gate guard refused another version of the performance gate's plugin, and of its API in dependency
// management, naming each (#25).
def log = new File(basedir, 'build.log').text

assert log.contains("The performance gate's plugin version was changed: soliscode-parent sets soliscode-performance-maven-plugin ") : 'the guard did not refuse the plugin version'
assert log.contains('and this build has 0-it.') : 'the guard did not name the version'
assert log.contains("The performance gate's API was changed by this project's dependency management") : 'the guard did not refuse the managed API version'
assert !log.contains('maven-plugin \\Q') : 'the guard message prints a regular expression'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert log.contains('BUILD FAILURE')
