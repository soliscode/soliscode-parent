// The gate guard failed the build, with each change this project makes, and Checkstyle never ran with them.
def log = new File(basedir, 'build.log').text

assert log.contains("The Checkstyle gate's plugin version was changed: soliscode-parent sets maven-checkstyle-plugin 3.6.0, and this build has 3.3.1.") : 'the guard did not refuse the plugin version'
assert log.contains("The Checkstyle gate's plugin dependencies were changed") : 'the guard did not refuse the engine version'
assert log.contains("The Checkstyle gate's execution soliscode-checkstyle was changed") : "the guard did not refuse the rules file in the parent's execution"
assert log.contains("A property set in this project's POM properties changes the Checkstyle gate") : 'the guard did not refuse checkstyle.excludes'
assert log.contains("A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the Checkstyle gate") : 'the guard did not refuse the property from MAVEN_OPTS'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('checkstyle:3.3.1:check') : "Checkstyle ran with the child's plugin"
assert !log.contains('You have 0 Checkstyle violations.') : "Checkstyle passed with the child's rules"
assert log.contains('BUILD FAILURE')
