// The build failed on banDynamicVersions, for the one version range this project names (#39).
def log = new File(basedir, 'build.log').text

assert log.contains('BanDynamicVersions failed with message') : 'the build did not fail on banDynamicVersions'
assert log.contains('Dependency org.apiguardian:apiguardian-api:jar:1.1.2 (test) is referenced with a banned dynamic version [1.1,2)') : 'the rule did not name the range'
assert !log.contains('Skipping Rule Enforcement') : 'the enforcer gate skipped itself'
assert log.contains('BUILD FAILURE')
