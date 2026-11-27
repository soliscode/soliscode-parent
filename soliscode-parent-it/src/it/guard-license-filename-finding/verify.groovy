// Added in #19: the gate guard refused soliscode-license's report name changed to the shipped check's, the one change this
// project makes.
def log = new File(basedir, 'build.log').text

assert log.contains("The licence gate's execution soliscode-license was changed") : 'the guard did not refuse the report name'
assert !log.contains('execution soliscode-license repeats a setting') : 'the repeated-setting rule failed instead'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('add-third-party (soliscode-license) @') : 'the licence gate ran'
assert log.contains('BUILD FAILURE')
