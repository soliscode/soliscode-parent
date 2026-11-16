// This child's own ArchUnit rule ran in default-test and passed, and the eight shared rules ran in the
// gate's execution and passed, without the child's archunit.properties refused (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
  [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
}
assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
def failed = cases.findAll { it.value != null }.keySet()
assert failed.isEmpty() : "shared rules failed: ${failed}"
def own = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.it.OwnArchitectureTest.xml')
assert own.exists() : 'the child\'s own rule did not run'
assert own.text.contains('testcase name="API_APART_FROM_IMPL"') : 'the child\'s own rule is not in its report'
assert !own.text.contains('<failure') : 'the child\'s own rule failed'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
assert log.contains('BUILD SUCCESS')
