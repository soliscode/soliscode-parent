// The build failed on the dependency gate, on the one dependency (#50).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-dependency-analysis) on project dependency-undeclared-finding: Dependency problems found') : 'the build did not fail on the dependency gate'
assert log =~ /Used undeclared dependencies found:\R.*jackson-core/ : 'the gate did not name jackson-core'
assert log.findAll(/dependencies found:/).size() == 1 : 'the gate reported something else too'
assert log.contains('BUILD FAILURE')
true
