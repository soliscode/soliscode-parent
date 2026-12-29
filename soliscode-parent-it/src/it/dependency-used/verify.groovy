// The dependency gate ran and passed, with the one listed dependency (#50).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-dependency-analysis) @ dependency-used ---') : 'the dependency gate did not run'
assert log.contains('No dependency problems found') : 'the dependency gate reported a problem'
assert new File(basedir, 'target/generated-sources/license/THIRD-PARTY-shipped.txt').text.contains('jackson-core') : 'the shipped licence gate did not see jackson-core'
assert log.contains('BUILD SUCCESS')
true
