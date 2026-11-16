// The architecture gate failed the build on its internal-package rule alone, naming the class outside the tree (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
  [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
}
assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
def failed = cases.findAll { it.value != null }.keySet()
assert failed == ['noInternalUseFromOutside'] as Set : "the rules that failed are ${failed}"
def message = cases.noInternalUseFromOutside
assert message.contains('com.soliscode.it.b.Outsider') : 'the rule does not name Outsider'
assert !message.contains('com.soliscode.it.a.Owner') && !message.contains('com.soliscode.it.a.sub.Sub') : 'the rule refused a class of the tree'
assert log.contains('BUILD FAILURE')
