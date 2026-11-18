// The gate guard refused the plugin's dependency, its execution in the build, and the API jar at 0-it, one message
// each (#25), at validate, before anything was measured.
def log = new File(basedir, 'build.log').text

assert log.contains('--- enforcer:3.7.0:enforce (soliscode-guard-performance) @ guard-performance-finding ---') : 'the performance guard did not run'
assert log.contains("The performance gate's plugin dependencies were changed") : 'the guard did not refuse the plugin dependency'
assert log.contains('The performance gate was bound into the build by this project') : 'the guard did not refuse the execution'
assert log.contains("The performance gate's API was changed by this project's dependencies: soliscode-parent manages soliscode-performance-api ") : 'the guard did not refuse the API jar at 0-it'
assert !log.contains('soliscode-performance-api \\Q') : 'the guard message prints a regular expression'
assert !log.contains("The performance gate's plugin version was changed") : 'the guard refused a version this project did not change'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(in-the-build) @') : 'the gate ran in the build'
assert log.contains('BUILD FAILURE')
