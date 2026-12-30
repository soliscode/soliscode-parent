// The gate compared with the release, and compatible changes passed (#51).
def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')
assert log.contains('(soliscode-api-compatibility) @ api-release') : 'the gate did not run'
assert !log.contains('japicmp skipped') : 'the gate was skipped'
def diff = new File(basedir, 'target/japicmp/soliscode-api-compatibility.diff').text
assert diff.contains('api-release-1.0.0.jar') : 'the gate did not compare with 1.0.0'
assert diff.contains('com.soliscode.it.release.Farewells') : 'the gate did not see the new class'
assert diff.contains('greetAll()') : 'the gate did not see the new default method'
assert !diff.contains('com.soliscode.it.release.internal') : 'an internal package was compared'
assert !diff.contains('com.soliscode.it.release.hidden') : 'the listed package was compared'
true
