// The profile's guard refused each property, from the command line and once from the JVM, and nothing was staged (#51)
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
def sources = ['the command line (-D)'] * 4 + ["the JVM's properties (.mvn/jvm.config, MAVEN_OPTS)"]
assert parts.size() == sources.size() : "expected ${sources.size()} builds, got ${parts.size()}"
sources.eachWithIndex { source, index ->
  assert parts[index].contains("A property set in ${source} would leave the SBOM, or a module of it, out of the release") : "build ${index + 1}: the guard did not refuse the property"
  assert parts[index].contains('BUILD FAILURE') : "build ${index + 1} passed"
  assert !parts[index].contains('(injected-central-publishing) @') : "build ${index + 1}: the publish goal ran"
}
assert !new File(basedir, 'target/central-publishing').exists() : 'a bundle was staged'
true
