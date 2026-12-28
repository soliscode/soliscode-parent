// The pre-merge category failed on a new missed mutant, and without a base branch (#48).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
assert parts[0].contains('mutastic: FAIL') : 'the new missed mutant did not fail the gate'
assert parts[0].contains('2 missed, 0 not covered, 0 caught of 2 mutants') : 'the gate counted more than the added line, which has two mutants'
assert parts[0].contains('the mutation score is below the threshold') : 'the build did not fail on the mutation score'
assert parts[1].contains('git knows no commit master') : 'the build did not fail on the missing base branch'
parts.each { assert it.contains('BUILD FAILURE') }
assert !parts[1].contains('mutastic: FAIL') && !parts[1].contains('mutastic: PASS') : 'the gate gave a verdict without a base branch'
true
