// The module's guard refused the file at the root before SpotBugs ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 1 : "expected 1 build(s), got ${parts.size()}"
parts.each { log ->
  assert log.contains("A file soliscode/spotbugs-exclude.xml in this module or where Maven was started would replace") : 'the guard did not refuse the file'
  assert log.contains('(soliscode-guard-spotbugs) on project guard-spotbugs-root-file-finding-dice') : 'another module failed'
  assert !log.contains('(soliscode-spotbugs) @') : 'SpotBugs ran'
  assert log.contains('BUILD FAILURE')
}
true
