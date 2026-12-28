// Each property ran its tries on its seed, by where it ran (mutation-testing.md, section 4; #48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 6 : "expected six builds, got ${parts.size()}"
parts.eachWithIndex { part, index -> assert part.contains('BUILD SUCCESS') : "build ${index + 1} failed" }

def runs = { build, property ->
  def file = new File(basedir, "target/tries/${build}/${property}")
  assert file.exists() : "${property} did not run in ${build}"
  file.readLines()
}
// Proptastic runs a property's body a few times more than its tries (ten, with 1.3.0), whatever their number
def ranTries = { build, property, expected ->
  runs(build, property).each {
    def count = it.split(' ')[0] as int
    assert count >= expected && count < expected + 50 : "${property} ran ${count} tries in ${build}, not ${expected}"
  }
}
[['default', 100], ['own', 250]].each { kind, own ->
  ['merge', 'release', 'iterate', 'mutation'].each { ranTries(it, "unit-${kind}", own) }
  ranTries('merge', "it-${kind}", own)
  ranTries('release', "it-${kind}", 10 * own)
  // the seed is fixed, so the inputs are the same in every build, and under mutation
  def inputs = ['merge', 'release', 'iterate', 'mutation'].collectMany { runs(it, "unit-${kind}") }.unique()
  assert inputs.size() == 1 : "unit-${kind} drew different inputs: ${inputs}"
  // an integration test draws the same inputs at every merge, and others at every release
  assert runs('merge', "it-${kind}") == runs('merge-again', "it-${kind}") : "it-${kind} drew different inputs in two merge builds"
  assert runs('release', "it-${kind}") != runs('release-again', "it-${kind}") : "it-${kind} drew the same inputs in two release builds"
}
assert !new File(basedir, 'target/tries/iterate/it-own').exists() : 'an integration test ran in the iteration category'
assert !new File(basedir, 'target/tries/mutation/it-own').exists() : 'an integration test ran under mutation'
assert parts[5].contains('proptastic:') && parts[5].contains('nothing found') : 'the fuzz search did not run, or found something'
true
