// The architecture gate failed the build on its cycle rule alone, naming both packages, though the command line
// names another directory of classes for it (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1).collectEntries { c ->
  [(c.find(/^name="([^"]*)"/) { all, n -> n }): (c.contains('<failure') || c.contains('<error')) ? c : null]
}
assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
def failed = cases.findAll { it.value != null }.keySet()
assert failed == ['noPackageCycles'] as Set : "the rules that failed are ${failed}"
assert cases.noPackageCycles.contains('com.soliscode.it.a') && cases.noPackageCycles.contains('com.soliscode.it.b') : 'the cycle does not name both packages'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (soliscode-architecture)') : 'the build did not fail on the gate'
assert log.contains('BUILD FAILURE')
