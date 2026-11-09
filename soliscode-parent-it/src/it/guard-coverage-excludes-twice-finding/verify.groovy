// The gate guard refused the second excludes list in the check's execution, as a repeated setting (#11).
def log = new File(basedir, 'build.log').text

assert log.contains("The coverage gate's execution soliscode-coverage-check repeats a setting soliscode-parent fixes there: one of dataFile, haltOnFailure, rules, excludes appears twice") : 'the guard did not refuse the second list'
assert !log.contains("soliscode-coverage-check was changed") : 'the second list was taken for a change to the parent list'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('Tests run:') : 'the tests ran'
assert log.contains('BUILD FAILURE')
