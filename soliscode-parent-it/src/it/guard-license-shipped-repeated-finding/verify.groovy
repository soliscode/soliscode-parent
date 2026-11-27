// Added in #19: the gate guard refused the second thirdPartyFilename in the shipped-scope execution, the one change this
// project makes, by the repeated-setting rule alone.
def log = new File(basedir, 'build.log').text

assert log.contains("The licence gate's execution soliscode-license-shipped repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated thirdPartyFilename'
assert !log.contains('soliscode-license-shipped was changed') : 'the configuration rule failed too'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-license-shipped) @') : 'the shipped-scope check ran'
assert log.contains('BUILD FAILURE')
