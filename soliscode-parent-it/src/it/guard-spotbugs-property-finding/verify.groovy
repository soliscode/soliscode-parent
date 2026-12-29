// The gate guard refused each change, one build each, before the gate ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def messages = [
    'command-line': "A property set in the command line (-D) changes the bug pattern gate: soliscode-parent refuses every spotbugs.* property",
    'pom': "A property set in this project's POM properties changes the bug pattern gate: soliscode-parent refuses every spotbugs.* property",
    'jvm': "A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the bug pattern gate: soliscode-parent refuses every spotbugs.* property",
    'command-line user.dir': "A property set in the command line (-D) changes the bug pattern gate",
    'pom user.dir': "A property set in this project's POM properties changes the bug pattern gate",
]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { name, message, index ->
  assert parts[index].contains(message) : "the guard did not refuse ${name}"
  assert parts[index].contains('BUILD FAILURE') : "the build with ${name} passed"
  assert !parts[index].contains('(soliscode-spotbugs) @') : "the gate ran with ${name}"
}
true
