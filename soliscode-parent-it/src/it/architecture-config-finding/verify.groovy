// The architecture gate refused the ArchUnit and JUnit configuration it found on its class path, naming each,
// and the one rule the filter left ran, not skipped by the dry run, and failed on it (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
  [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
}
assert cases.size() == 1 : "the gate ran ${cases.size()} rules, not 1"
def failed = cases.findAll { it.value != null }.keySet()
assert failed == ['noJodaTime'] as Set : "the rules that failed are ${failed}"
def message = cases.noJodaTime
assert message.contains('The architecture gate cannot check this module') : 'the rule did not fail on the gate refusal'
['archunit.properties', 'archunit_ignore_patterns.txt', 'META-INF/services/org.junit.platform.launcher.PostDiscoveryFilter'].each {
  assert message.contains(it) : "the refusal does not name ${it}"
}
assert !message.contains('skipped') && !report.text.contains('<skipped') : 'the dry run skipped the rule'
assert log.contains('BUILD FAILURE')
