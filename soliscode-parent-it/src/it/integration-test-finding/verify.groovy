// The pre-merge category and the full suite each failed on the untagged integration test, through Failsafe's verify,
// though -Dmaven.test.failure.ignore is set in the second (categories.md, sections 3 and 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->
  assert log.contains('BUILD FAILURE')
  assert log.contains('FailingIT') : 'the integration test did not run'
  assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-failsafe-plugin:3.6.1:verify (soliscode-integration-test)') : 'the build did not fail on the integration tests'
}
true
