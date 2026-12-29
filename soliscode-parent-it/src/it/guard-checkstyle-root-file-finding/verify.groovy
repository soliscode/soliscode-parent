// The module's guard refused the file at the root before Checkstyle ran (#50).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 3 : "expected 3 build(s), got ${parts.size()}"
parts.eachWithIndex { log, index ->
  assert log.contains(index == 2 ? 'A property set in the command line (-D) changes the Checkstyle gate' : "A file soliscode/checkstyle.xml in this module, in a parent project's directory or where Maven was started would replace") : "build ${index + 1}: the guard did not refuse it"
  assert log.contains('(soliscode-guard-checkstyle) on project guard-checkstyle-root-file-finding-dice') : 'another module failed'
  assert !log.contains('(soliscode-checkstyle) @') : 'Checkstyle ran'
  assert log.contains('BUILD FAILURE')
}
true
