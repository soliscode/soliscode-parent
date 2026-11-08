// The build failed, and on NullAway: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('[NullAway]') : 'the build did not fail on NullAway'
assert log.contains('BUILD FAILURE')
