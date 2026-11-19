// The gate guard refused the fixtures jar at another version than the parent's (#26), at validate, before anything
// was measured.
def log = new File(basedir, 'build.log').text

assert log.contains('--- enforcer:3.7.0:enforce (soliscode-guard-performance) @ guard-performance-fixtures-finding ---') : 'the performance guard did not run'
assert log.contains("The performance gate's plugin dependencies were changed") : 'the guard did not refuse the fixtures jar at 0-it'
assert !log.contains('soliscode-performance: guard-performance-fixtures-finding: measured') : 'the gate measured'
assert log.contains('BUILD FAILURE')
