// The gate guard failed the build, with each change this project makes to the licence gate.
def log = new File(basedir, 'build.log').text

assert log.contains("The licence gate's plugin version was changed: soliscode-parent sets license-maven-plugin 2.6.0, and this build has 2.5.0.") : 'the guard did not refuse the plugin version'
assert log.contains("The licence gate's plugin dependencies were changed") : 'the guard did not refuse the other build-tools'
assert log.contains("The licence gate's execution soliscode-license was changed") : "the guard did not refuse the child's allowed list"
assert log.contains("A property set in this project's POM properties changes the licence gate") : 'the guard did not refuse license.includedTypes'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('add-third-party (soliscode-license)') : "the licence gate ran with the child's settings"
assert log.contains('BUILD FAILURE')
