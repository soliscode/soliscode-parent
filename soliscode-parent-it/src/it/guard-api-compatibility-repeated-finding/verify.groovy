// The gate guard refused each change, one build each, before the gate ran (#51).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'skip': "The API compatibility gate's execution soliscode-api-compatibility repeats an element",
    'parameter': "The API compatibility gate's execution soliscode-api-compatibility repeats an element",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-api-compatibility) @') : "the gate ran with ${name}"
}
true
