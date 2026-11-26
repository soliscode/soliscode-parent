// The coverage gate's guard refused each way to count the integration tests, plugin-level and in the parent's
// execution, and let another agent pass (categories.md, section 3).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 8 : "expected eight builds, got ${parts.size()}"
def plugin = "The coverage gate was changed by this project's Failsafe configuration"
def execution = "The coverage gate was changed by this project's configuration of Failsafe's execution soliscode-integration-test"
[0: plugin, 1: execution, 2: plugin, 3: plugin, 5: plugin, 7: execution].each { i, message ->
  assert parts[i].contains('BUILD FAILURE') : "case ${i + 1} passed"
  assert parts[i].contains('(soliscode-guard-coverage)') && parts[i].contains(message) : "case ${i + 1} did not fail on the guard's Failsafe rule"
}
assert parts[4].contains('BUILD SUCCESS') : 'another agent was refused'
assert parts[6].contains('BUILD SUCCESS') : 'an empty soliscode.failsafe.argLine was refused'
true
