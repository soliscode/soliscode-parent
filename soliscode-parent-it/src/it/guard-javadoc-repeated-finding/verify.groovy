// The gate guard refused the second skip in the Javadoc gate's execution, the one change this project makes (#10).
def log = new File(basedir, 'build.log').text

assert log.contains("The Javadoc gate's execution soliscode-javadoc repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the repeated skip'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('javadoc-no-fork (soliscode-javadoc)') : 'the gate ran'
assert !log.contains('javadoc-no-fork report goal') : 'Javadoc ran, and skipped itself'
assert log.contains('BUILD FAILURE')
