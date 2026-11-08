// The gate guard failed the build, with each change this project makes to the Javadoc gate.
def log = new File(basedir, 'build.log').text

assert log.contains("The Javadoc gate's plugin version was changed: soliscode-parent sets maven-javadoc-plugin 3.12.0, and this build has 3.11.2.") : 'the guard did not refuse the plugin version'
assert log.contains("The Javadoc gate's execution soliscode-javadoc was changed") : 'the guard did not refuse the plugin-level excludePackageNames'
assert log.contains("A property set in this project's POM properties changes the enforcer or Javadoc gate") : 'the guard did not refuse maven.javadoc.skippedModules'
assert log.contains("A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the enforcer or Javadoc gate") : 'the guard did not refuse additionalJOption'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('javadoc:3.11.2') : "Javadoc ran with the child's plugin"
assert log.contains('BUILD FAILURE')
