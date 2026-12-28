// The mutation gate failed the build, on code the coverage gate passed (#48).
def log = new File(basedir, 'build.log').text

assert log.contains('All coverage checks have been met.') : 'the coverage gate did not pass'
assert log.contains('(soliscode-mutation) @ mutation-finding') : 'the mutation gate did not run'
assert log.contains('score 0.0% (threshold 50)') : 'the gate did not score the missed mutant at this project\'s minimum'
assert log.contains('(soliscode-mutation) on project mutation-finding: the mutation score is below the threshold') : 'the build did not fail on the mutation score'
assert !log.contains("The mutation gate's execution soliscode-mutation was changed") : 'the guard took the plugin-level values for a change'
assert log.contains('BUILD FAILURE')
