// The gate guard refused each change to the mutation gate in the POM, one build each (#48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def changed = "The mutation gate's execution soliscode-mutation was changed by this project's configuration"
def messages = ['threshold': changed, 'jdk': changed, 'testsFrom': changed,
    'since': 'The mutation gate was narrowed to changed lines',
    'skipTests': "A property set in this project's POM properties changes the mutation gate",
    'the minimum\'s expression': "The mutation gate's execution soliscode-mutation-minimum was changed by this project's configuration"]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-mutation) @') : "the gate ran with ${name}"
}
true
