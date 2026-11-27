// The gate guard refused this project's one change to the rules #39 added, test given back to requireUpperBoundDeps'
// excludedScopes, with the rules otherwise as the parent's, before the gate ran.
def log = new File(basedir, 'build.log').text

assert log.contains("The enforcer gate's execution soliscode-enforcer was changed") : 'the guard did not refuse the change to the rules'
assert log.contains('enforce (soliscode-guard)') : 'the build did not fail on the guard'
assert !log.contains('enforce (soliscode-enforcer)') : 'the gate ran'
assert log.contains('BUILD FAILURE')
