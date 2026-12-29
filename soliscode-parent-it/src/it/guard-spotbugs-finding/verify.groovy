// The gate guard refused each change, one build each, before the gate ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'version': "The bug pattern gate's plugin version was changed",
    'dependency': "The bug pattern gate's plugin dependencies were changed",
    'threshold': "The bug pattern gate's execution soliscode-spotbugs was changed",
    'plugins': "The bug pattern gate's execution soliscode-spotbugs was changed",
    'only-analyze': "The bug pattern gate's execution soliscode-spotbugs was changed",
    'omit-visitors': "The bug pattern gate's execution soliscode-spotbugs was changed",
    'phase': "The bug pattern gate's execution soliscode-spotbugs was moved out of its phase",
    'goals': "The bug pattern gate's execution soliscode-spotbugs has other goals",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-spotbugs) @') : "the gate ran with ${name}"
}
true
