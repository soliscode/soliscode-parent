// The gate guard compared the version with the installed parent's literal, not with the property.
def log = new File(basedir, 'build.log').text

assert log.contains("The Checkstyle gate's plugin version was changed: soliscode-parent sets maven-checkstyle-plugin 3.6.0, and this build has 3.3.1.") : 'the guard did not refuse the version property'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('checkstyle:3.3.1:check') : "Checkstyle ran at the child's version"
assert !log.contains('\\Q\\E\\Q') : 'the installed parent still holds a marker where a literal should be'
assert log.contains('BUILD FAILURE')
