// The build failed, and on Javadoc: the one finding this project holds.
// Added in #43: the full suite and the pre-merge category (-P soliscode-merge) each fail on it, each in its own part of
// the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->

  assert log.contains('warning: no comment') : 'the build did not fail on Javadoc'
  assert log.contains('BUILD FAILURE')
}
true
