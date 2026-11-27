// The build failed, and on NullAway in JSpecify mode (#15): the lambda's null returned into a Function<String, String>,
// which NullAway's standard mode does not report (this code passes every gate of a parent without the mode).
def log = new File(basedir, 'build.log').text

assert log.contains('Greeter.java:[23,49] [NullAway] returning @Nullable expression from method with @NonNull return type') : 'the build did not fail on the lambda in JSpecify mode'
assert log.contains('BUILD FAILURE')
