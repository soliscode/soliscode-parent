// The gate guard refused the exclude this project appends to the parent's list, in the check and in the report (#11).
def log = new File(basedir, 'build.log').text

assert log.contains("The coverage gate's execution soliscode-coverage-check was changed by this project's configuration of jacoco-maven-plugin") : 'the guard did not refuse the exclude in the check'
assert log.contains("The coverage gate's execution soliscode-coverage-report was changed by this project's configuration of jacoco-maven-plugin") : 'the guard did not refuse the exclude in the report'
assert !log.contains('repeats a setting') : 'the exclude was taken for a repeated setting'
assert log.contains("The coverage gate was changed by this project's plugin-level configuration of jacoco-maven-plugin") : 'the guard did not refuse the exclude at plugin level'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
assert !log.contains('Tests run:') : 'the tests ran'
assert log.contains('BUILD FAILURE')
