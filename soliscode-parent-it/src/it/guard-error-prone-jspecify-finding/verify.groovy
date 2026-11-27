// The gate guard failed the build on JSpecify mode turned off, before compiling.
def log = new File(basedir, 'build.log').text

assert log.contains("The ErrorProne gate's execution default-compile was changed") : 'the guard did not refuse JSpecifyMode=false'
assert log.contains('Failed to execute goal org.apache.maven.plugins:maven-enforcer-plugin') : 'the build did not fail on the guard'
// the compiler's own banner, at any version: the guard at validate must stop the build before compile starts
assert !(log =~ /--- compiler:\S+:compile \(default-compile\)/) : 'the compiler ran'
assert log.contains('BUILD FAILURE')
