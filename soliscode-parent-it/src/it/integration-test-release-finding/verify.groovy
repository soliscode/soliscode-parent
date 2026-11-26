// The pre-merge category passed without running the release test; the full suite failed on it (categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
assert parts[0].contains('BUILD SUCCESS') : 'the pre-merge category failed'
assert parts[0].contains('(soliscode-integration-test) @ integration-test-release-finding') : 'Failsafe did not run'
assert !parts[0].contains('ReleaseFailingIT') : 'the pre-merge category ran the release test'
assert parts[1].contains('BUILD FAILURE')
assert parts[1].contains('ReleaseFailingIT') : 'the full suite did not run the release test'
assert parts[1].contains('Failed to execute goal org.apache.maven.plugins:maven-failsafe-plugin:3.6.1:verify (soliscode-integration-test)') : 'the full suite did not fail on the integration tests'
true
