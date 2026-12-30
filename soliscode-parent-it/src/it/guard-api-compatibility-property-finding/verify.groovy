// The gate guard refused each change, one build each, before the gate ran (#51).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'command-line': "A property set in the command line (-D) changes the API compatibility gate",
    'pom': "A property set in this project's POM properties changes the API compatibility gate",
    'jvm': "A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the API compatibility gate",
    'command-line unreleased': "A property set in the command line (-D) changes the API compatibility gate",
    'jvm unreleased': "A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the API compatibility gate",
    'pom unreleased': "or its property soliscode.api.unreleased",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-api-compatibility) @') : "the gate ran with ${name}"
}
true
