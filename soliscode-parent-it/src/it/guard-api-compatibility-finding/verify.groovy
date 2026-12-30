// The gate guard refused each change, one build each, before the gate ran (#51).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'version': "The API compatibility gate's plugin version was changed",
    'dependency': "The API compatibility gate's plugin dependencies were changed",
    'phase': "The API compatibility gate's execution soliscode-api-compatibility was moved out of its phase",
    'skip': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'only-binary': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'system-path': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'wildcard': "The API compatibility gate's list of packages that are not API was changed",
    'class': "The API compatibility gate's list of packages that are not API was changed",
    'helper': "The API compatibility gate's helper execution soliscode-api-version, which tells the gate whether this module has a release, was changed",
    'helper-phase': "The API compatibility gate's helper execution soliscode-api-unreleased, which tells the gate whether this module has a release, was changed",
    'hyphen-append': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'hyphen': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'misplaced': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'nested': "The API compatibility gate's execution soliscode-api-compatibility was changed",
    'self-closed': "The API compatibility gate's execution soliscode-api-compatibility was changed",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-api-compatibility) @') : "the gate ran with ${name}"
}
true
