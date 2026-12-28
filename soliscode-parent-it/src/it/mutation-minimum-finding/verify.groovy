// The mutation gate's minimum has no default (#48).
def log = new File(basedir, 'build.log').text

assert log.contains('A module with main code sets mutation.minimum.score') : 'the missing minimum was not refused'
assert !log.contains('Tests run:') : 'the tests ran'
assert log.contains('BUILD FAILURE')
