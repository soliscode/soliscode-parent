// The Checkstyle guard refused each property, one build each, before Checkstyle ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def commandLine = 'A property set in the command line (-D) changes the Checkstyle gate'
def pom = "A property set in this project's POM properties changes the Checkstyle gate"
def jvm = "A property set in the JVM's properties (.mvn/jvm.config, MAVEN_OPTS) changes the Checkstyle gate"
def messages = [commandLine, pom, commandLine, pom, jvm]
assert parts.size() == messages.size() : "expected ${messages.size()} builds, got ${parts.size()}"
messages.eachWithIndex { message, index ->
  assert parts[index].contains(message) : "build ${index + 1}: the guard did not refuse the property"
  assert parts[index].contains('BUILD FAILURE') : "build ${index + 1} passed"
  assert !parts[index].contains('(soliscode-checkstyle) @') : "build ${index + 1}: Checkstyle ran"
}
true
