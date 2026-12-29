// The build failed on the dependency gate, on the one dependency (#50).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-dependency-analysis) on project dependency-unused-finding: Dependency problems found') : 'the build did not fail on the dependency gate'
assert log =~ /Unused declared dependencies found:\R.*commons-lang3/ : 'the gate did not name commons-lang3'
assert log.findAll(/dependencies found:/).size() == 1 : 'the gate reported something else too'
assert log.contains('BUILD FAILURE')
true
