// The build failed on each of the five bannedDependencies rules, for the one artifact of each this project depends
// on, at test, runtime and provided scope, each with the message that says what to use instead (#39).
def log = new File(basedir, 'build.log').text

[
  'commons-logging is not allowed': 'commons-logging:commons-logging:jar:1.3.5 <--- banned',
  'Log4j 1.x (log4j:log4j) is not allowed': 'log4j:log4j:jar:1.2.17 <--- banned',
  'JUnit 4 (junit:junit) and the JUnit Vintage engine (org.junit.vintage) are not allowed': 'junit:junit:jar:4.13.2 <--- banned',
  'Joda-Time (joda-time:joda-time) is not allowed': 'joda-time:joda-time:jar:2.15.1 <--- banned',
  'A Java EE API whose packages moved to jakarta.* is not allowed': 'javax.servlet:javax.servlet-api:jar:3.1.0 <--- banned',
].each { message, artifact ->
  assert log.contains(message) : "the build did not fail on the ban: ${message}"
  assert log.contains(artifact) : "the ban did not name ${artifact}"
}
(7..11).each { assert log.contains("Rule ${it}: org.apache.maven.enforcer.rules.dependency.BannedDependencies failed") : "Rule ${it} did not fail" }
assert !log.contains('Skipping Rule Enforcement') : 'the enforcer gate skipped itself'
assert log.contains('BUILD FAILURE')
