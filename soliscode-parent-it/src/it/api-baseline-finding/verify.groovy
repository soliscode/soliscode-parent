// A missing or wrong baseline is refused at validate, and one that cannot be found fails the gate (#51).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'no baseline': 'A module with main code sets soliscode.api.baseline',
    'a snapshot': "soliscode.api.baseline is a release's version",
    'another major': 'soliscode.api.baseline is 0.9.0, and this build is 1.0.3',
    'the version being built': 'soliscode.api.baseline is 1.0.3, and this build is 1.0.3',
    'a release that does not exist': '(soliscode-api-compatibility) on project api-release: The following artifacts could not be resolved: com.soliscode.it:api-release:jar:1.0.2',
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the build did not fail on ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert parts[index].contains('(soliscode-api-compatibility) @') == (index == 4) : "the gate ran, or did not, with ${name}"
}
true
