// The fuzzing profile was refused without the iteration category, before any test ran (#48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each {
  assert it.contains('This build asks for the fuzzing profile without the iteration category') : 'the profile was not refused'
  assert it.contains('BUILD FAILURE')
  assert !it.contains('Tests run:') : 'the tests ran'
}
true
