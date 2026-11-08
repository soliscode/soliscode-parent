// The gate guard ran, though enforcer.skipRules names its rule and enforcer.rules names another, and failed the build with each change this project makes.
def log = new File(basedir, 'build.log').text

assert log.contains("The enforcer gate's plugin version was changed: soliscode-parent sets maven-enforcer-plugin 3.7.0, and this build has 3.6.1.") : 'the guard did not refuse the plugin version'
assert log.contains("The enforcer gate's execution soliscode-enforcer was changed") : 'the guard did not refuse the exclude added to dependencyConvergence'
assert log.contains("A property set in this project's POM properties changes the enforcer or Javadoc gate") : 'the guard did not refuse enforcer.skipRules and enforcer.rules'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('AlwaysPass') : 'enforcer.rules replaced the configured rules'
assert log.contains('BUILD FAILURE')
