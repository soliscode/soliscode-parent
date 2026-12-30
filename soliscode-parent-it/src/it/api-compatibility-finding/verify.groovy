// The build failed on the API compatibility gate, on the lost method (#51).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-api-compatibility) on project api-release: There is at least one incompatibility: com.soliscode.it.release.Greetings.goodbye():METHOD_REMOVED') : 'the gate did not fail on the change'
assert log.contains('(early) @ api-release') : 'the property was not set during the build'
assert log.contains('BUILD FAILURE')
true
