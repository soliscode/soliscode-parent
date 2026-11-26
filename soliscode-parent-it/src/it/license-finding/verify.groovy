// The build failed, and on the licence gate: license-non-osi's licence is not on the allowed list.
// Added in #43: the full suite and the pre-merge category (-P soliscode-merge) each fail on it, each in its own part of
// the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->

  assert log.contains("License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies") : 'the gate did not find the licence'
  assert log.contains('There are some forbidden licenses used') : 'the build did not fail on the licence gate'
  assert !log.contains('All files are up to date, skip goal execution.') : 'the plugin skipped the check (force)'
  assert log.contains('BUILD FAILURE')
}
true
