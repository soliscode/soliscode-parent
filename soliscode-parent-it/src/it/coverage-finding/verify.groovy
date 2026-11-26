// The build failed, and on the coverage check: the one finding this project holds.
// Added in #43: the full suite and the pre-merge category (-P soliscode-merge) each fail on it, each in its own part of
// the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->

  assert log.contains('Coverage checks have not been met.') : 'the build did not fail on the coverage check'
  assert log =~ /Rule violated for bundle coverage-finding: lines covered ratio is 0\.\d+, but expected minimum is 0\.90/ : 'the line rule did not fail the build'
  assert !log.contains('Rule violated for method') : 'the method rule failed too (#18), so the build did not fail on the line rule alone'
  assert log.contains('BUILD FAILURE')

  // The report is the last build's (no clean between them). The report at verify read the data the gate checked, though this project sets jacoco.dataFile elsewhere (#6)
  assert new File(basedir, 'target/site/jacoco/jacoco.csv').exists() : 'the verify report did not read target/jacoco.exec'
}
true
