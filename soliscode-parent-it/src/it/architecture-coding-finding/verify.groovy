// The architecture gate failed the build on the five general coding rules, each naming its class, with the
// switches set; the class of the same name as the rules jar's did not run in its place (#17).
// Added in #43: the full suite and the pre-merge category (-P soliscode-merge) each fail on it, each in its own part of
// the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->
  // the report is the last build's (no clean between them); the log's own part tells the two apart
  def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
  assert report.exists() : 'the architecture gate did not run'
  def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
    [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
  }
  assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
  def failed = cases.findAll { it.value != null }.keySet()
  def expected = [noStandardStreams: 'com.soliscode.it.Report', noJavaUtilLogging: 'com.soliscode.it.Logs',
    noGenericExceptions: 'com.soliscode.it.Thrower', noFieldInjection: 'com.soliscode.it.Injected',
    noJodaTime: 'com.soliscode.it.Dates']
  assert failed == expected.keySet() : "the rules that failed are ${failed}"
  expected.each { rule, name -> assert cases[rule].contains(name) : "${rule} does not name ${name}" }
  assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (soliscode-architecture)') : 'the build did not fail on the gate'
  assert log.contains('BUILD FAILURE')
}
true
