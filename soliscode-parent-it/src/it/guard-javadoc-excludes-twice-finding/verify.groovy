// The gate guard refused the second sourceFileExcludes list, the one change this project makes (#9), since #10 with
// its message for a repeated setting.
def log = new File(basedir, 'build.log').text

assert log.contains("The Javadoc gate's execution soliscode-javadoc repeats a setting soliscode-parent fixes there") : 'the guard did not refuse the second sourceFileExcludes'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('javadoc-no-fork (soliscode-javadoc)') : 'Javadoc ran'
assert log.contains('BUILD FAILURE')
