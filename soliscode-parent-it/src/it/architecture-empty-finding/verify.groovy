// The architecture gate failed every rule of a module with no class in the SolisCode packages, each because it
// had no class to check (#17).
def log = new File(basedir, 'build.log').text
def report = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert report.exists() : 'the architecture gate did not run'
def cases = report.text.split('<testcase ').drop(1)
assert cases.size() == 8 : "the gate ran ${cases.size()} rules, not 8"
cases.each { c ->
  assert c.contains('failed to check any classes') : "a rule did not fail for having no class: ${c.take(80)}"
}
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (soliscode-architecture)') : 'the build did not fail on the gate'
assert log.contains('BUILD FAILURE')
