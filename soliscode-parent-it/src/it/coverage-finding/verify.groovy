// The build failed, and on the coverage check: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('Coverage checks have not been met.') : 'the build did not fail on the coverage check'
assert log.contains('BUILD FAILURE')
