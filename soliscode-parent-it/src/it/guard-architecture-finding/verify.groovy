// The gate guard refused the changes this project makes to the architecture gate, one message each (#17).
def log = new File(basedir, 'build.log').text

assert log.contains("The architecture gate's plugin version was changed: soliscode-parent sets maven-surefire-plugin 3.6.1, and this build has 3.5.4") : 'the guard did not refuse the version'
assert log.contains("The architecture gate's plugin dependencies were changed") : 'the guard did not refuse the plugin dependency'
assert log.contains("The architecture gate's execution soliscode-architecture was changed by this project's configuration of maven-surefire-plugin") : 'the guard did not refuse the execution'
assert log.contains("The architecture gate's execution soliscode-architecture was moved out of its phase by this project's POM: soliscode-parent binds it to prepare-package") : 'the guard did not refuse the phase'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('(soliscode-architecture) @') : 'the gate ran'
assert log.contains('BUILD FAILURE')
