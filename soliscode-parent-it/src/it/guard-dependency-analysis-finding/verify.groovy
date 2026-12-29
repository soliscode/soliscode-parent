// The gate guard refused each change, one build each, before the gate ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'version': "The dependency gate's plugin version was changed",
    'ignored': "The dependency gate's execution soliscode-dependency-analysis was changed",
    'list': "The dependency gate's execution soliscode-dependency-analysis was changed",
    'phase': "The dependency gate's execution soliscode-dependency-analysis was moved out of its phase",
    'property': "A property set in the command line (-D) changes the dependency gate",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-dependency-analysis) @') : "the gate ran with ${name}"
}
true
