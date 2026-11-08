// The build failed, and on Javadoc: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('warning: no comment') : 'the build did not fail on Javadoc'
assert log.contains('BUILD FAILURE')
