// The mutation gate ran without the excluded test, which Surefire ran (#48).
def log = new File(basedir, 'build.log').text

assert log.contains('Tests run: 2, Failures: 0') : 'Surefire did not run both tests'
assert log.contains('(soliscode-mutation) @ mutation-excluded') : 'the mutation gate did not run'
assert log.contains('mutastic: PASS') : 'the mutation gate did not pass'
assert log.contains('BUILD SUCCESS')
