// The gate guard refused each change, one build each, before the gate ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'repeated': "The bug pattern gate's execution soliscode-spotbugs repeats a setting",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-spotbugs) @') : "the gate ran with ${name}"
}
true
