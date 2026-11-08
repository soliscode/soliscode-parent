// The build failed, and on the enforcer: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('A module with main code sets jacoco.minimum.coverage') : 'the build did not fail on the enforcer'
assert log.contains('BUILD FAILURE')
