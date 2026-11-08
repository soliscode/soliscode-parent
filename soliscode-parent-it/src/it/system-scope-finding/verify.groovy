// The build failed, and on the enforcer's ban of the system scope, before the licence gate, which skips that
// scope, could pass the dependency.
def log = new File(basedir, 'build.log').text

assert log.contains('A system-scope dependency is not allowed') : 'the build did not fail on the system-scope ban'
assert log.contains('com.soliscode.it:system-scoped:jar:1') : 'the ban did not name the dependency'
assert log.contains('BUILD FAILURE')
