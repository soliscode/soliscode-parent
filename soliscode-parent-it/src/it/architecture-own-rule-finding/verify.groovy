// This child's own ArchUnit rule failed the build in default-test, with its message; the shared rules
// were not the cause (#17).
def log = new File(basedir, 'build.log').text
def own = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.it.OwnArchitectureTest.xml')
assert own.exists() : 'the child\'s own rule did not run'
assert own.text.contains("this library's api is apart from its implementation") : 'the child\'s own rule did not fail with its message'
assert own.text.contains('com.soliscode.it.api.Greeting') : 'the rule does not name the api class'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (default-test)') : 'the build did not fail in default-test'
assert !log.contains('(soliscode-architecture) @') : 'the shared rules ran, and may be the cause'
assert log.contains('BUILD FAILURE')
