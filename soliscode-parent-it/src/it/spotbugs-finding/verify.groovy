// The build failed on the bug pattern gate, on SpotBugs's finding and on FindSecBugs's, in both categories (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected 2 builds, got ${parts.size()}"
parts.each {
  assert it.contains('(soliscode-spotbugs) on project spotbugs-finding: failed with 2 bugs and 0 errors') : 'the build did not fail on the two findings'
  assert it.contains('DMI_RANDOM_USED_ONLY_ONCE') : 'SpotBugs did not report its finding'
  assert it.contains('PREDICTABLE_RANDOM') : 'FindSecBugs did not report its finding'
  assert it.contains('No dependency problems found') : 'the dependency gate did not pass'
  assert it.contains('BUILD FAILURE')
}
true
