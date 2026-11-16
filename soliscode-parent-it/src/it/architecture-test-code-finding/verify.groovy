// The architecture gate failed the build on its test-code rule alone, naming the three main classes and not
// the test package's, though a property takes the tests jar off default-test's class path (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
  [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
}
assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
def failed = cases.findAll { it.value != null }.keySet()
assert failed == ['noTestCodeInMain'] as Set : "the rules that failed are ${failed}"
def message = cases.noTestCodeInMain
['com.soliscode.it.UsesAssertJ', 'com.soliscode.it.UsesJUnit', 'com.soliscode.it.UsesTestJar'].each {
  assert message.contains(it) : "the rule does not name ${it}"
}
assert message.contains('com.soliscode.it.testjar.Fixture is a test class') : 'the tests jar class was not known as a test class'
assert !message.contains('com.soliscode.it.test.Support') : 'the rule refused the test package'
assert log.contains('BUILD FAILURE')
