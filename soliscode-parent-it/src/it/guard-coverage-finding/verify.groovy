// The gate guard failed the build, with each change this project makes to the coverage gate.
def log = new File(basedir, 'build.log').text

assert log.contains("The coverage gate's plugin version was changed: soliscode-parent sets jacoco-maven-plugin 0.8.16, and this build has 0.8.14.") : 'the guard did not refuse the plugin version'
assert log.contains("The coverage gate's execution soliscode-coverage-check was changed") : 'the guard did not refuse the zero minimum'
assert log.contains("The coverage gate's execution soliscode-coverage-report was changed") : 'the guard did not refuse the includes in the report (#11)'
assert log.contains("The coverage gate was changed by this project's Surefire configuration") : 'the guard did not refuse the plain argLine'
assert log.contains("A property set in this project's POM properties changes the coverage gate") : 'the guard did not refuse jacoco.propertyName'
assert log.contains("The coverage gate was changed by this project's plugin-level configuration of jacoco-maven-plugin") : 'the guard did not refuse the plugin-level excludes (#11)'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('Tests run:') : 'the tests ran'
assert log.contains('BUILD FAILURE')
