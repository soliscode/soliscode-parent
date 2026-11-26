// The build failed, and on the enforcer's ban of the system scope, before the licence gate, which skips that
// scope, could pass the dependency.
// Added in #43: the full suite and the pre-merge category (-P soliscode-merge) each fail on it, each in its own part of
// the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->

  assert log.contains('A system-scope dependency is not allowed') : 'the build did not fail on the system-scope ban'
  assert log.contains('com.soliscode.it:system-scoped:jar:1') : 'the ban did not name the dependency'
  assert log.contains('BUILD FAILURE')
}
true
