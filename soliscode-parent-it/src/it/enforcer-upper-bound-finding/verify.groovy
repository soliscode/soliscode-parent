// The build failed on requireUpperBoundDeps, in the test scope, which the rule leaves out unless the parent empties
// its excludedScopes, and not on dependencyConvergence, which the pin satisfies (#39).
def log = new File(basedir, 'build.log').text

assert log.contains('RequireUpperBoundDeps failed with message') : 'the build did not fail on requireUpperBoundDeps'
assert log.contains('Require upper bound dependencies error for org.apache.commons:commons-lang3:3.18.0 [test]') : 'the rule did not name the pinned dependency'
assert log.contains('DependencyConvergence passed') : 'dependencyConvergence failed too, so the finding is not the upper bound alone'
assert !log.contains('Skipping Rule Enforcement') : 'the enforcer gate skipped itself'
assert log.contains('BUILD FAILURE')
