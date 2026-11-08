// The build failed, and on Checkstyle: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('[AvoidStarImport]') : 'the build did not fail on Checkstyle'
assert log.contains('BUILD FAILURE')
