// The build failed on the API compatibility gate, on the new abstract method (#51).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-api-compatibility) on project api-release: There is at least one incompatibility: com.soliscode.it.release.Greeter.leave(java.lang.String):METHOD_ADDED_TO_INTERFACE') : 'the gate did not fail on the change'
assert !log.contains('METHOD_REMOVED') : 'another change failed the gate too'
assert log.contains('BUILD FAILURE')
true
