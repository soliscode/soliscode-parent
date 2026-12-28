// The pre-merge category measured the changed lines alone, in a reactor with modules that have no main code (#48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
def merge = parts[0]
['mutation-merge', 'mutation-merge-notes', 'mutation-merge-core'].each {
  assert merge.contains("(soliscode-guard-merge) @ ${it} ---") : "the pre-merge guard did not run in ${it}"
}
assert merge.contains('(soliscode-mutation) @ mutation-merge-core ---') : 'the mutation gate did not run'
assert !merge.contains('(soliscode-guard-mutation-full)') : 'the guard of a full run ran'
assert merge.contains('score 100.0% (threshold 100)') : 'the changed lines did not score 100'
assert merge.contains('BUILD SUCCESS')
def full = parts[1]
assert full.contains('mutastic: FAIL') : 'the full suite did not count the old missed mutant'
assert full.contains('BUILD FAILURE')
true
