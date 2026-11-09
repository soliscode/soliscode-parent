// The gate guard refused the second skipAddThirdParty in the licence gate's execution, the one change this project makes (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The licence gate's execution soliscode-license repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated skipAddThirdParty'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('add-third-party (soliscode-license)') : 'the gate ran'
assert !log.contains('skip flag is on') : 'the licence gate ran, and skipped itself'
assert log.contains('BUILD FAILURE')
