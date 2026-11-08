// The build failed, and on ErrorProne, through failOnWarning: the one finding this project holds.
def log = new File(basedir, 'build.log').text

assert log.contains('[ReferenceEquality]') : 'the build did not fail on ErrorProne, through failOnWarning'
assert log.contains('warnings found and -Werror specified') : 'the build did not fail on ErrorProne, through failOnWarning'
assert log.contains('BUILD FAILURE')
