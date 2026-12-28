// The gate guard refused a mutastic property from each place Mutastic reads one, one build each (#48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def jvm = "A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) or the environment changes the mutation gate"
def messages = ['the command line': 'A property set in the command line (-D) changes the mutation gate',
    'the POM': "A property set in this project's POM properties changes the mutation gate",
    'the JVM': jvm, 'the environment': jvm]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { place, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse the property from ${place}"
  assert parts[index].contains('BUILD FAILURE') : "the build with the property from ${place} passed"
  assert !parts[index].contains('(soliscode-mutation) @') : "the gate ran with the property from ${place}"
}
true
