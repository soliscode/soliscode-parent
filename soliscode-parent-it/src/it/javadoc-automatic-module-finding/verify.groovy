// The build failed, and on Javadoc in squares, documented on the class path (#42): the one finding this project
// holds, Square.side() with no comment. The {@inheritDoc} comments found the methods they override.
def log = new File(basedir, 'build.log').text

assert log.contains("(soliscode-javadoc) @ javadoc-automatic-module-finding-squares ---") : 'the Javadoc gate did not run in squares'
assert log =~ /Square\.java:\d+: warning: no comment/ : 'the build did not fail on the missing comment'
// javadoc keeps its options file after a run that fails: the module was on the class path, not patched as a module
def options = new File(basedir, 'squares/target/reports/apidocs/options').text
assert !options.contains('--patch-module') && options.contains('-classpath') : "squares was documented as a module:\n$options"
assert !log.contains('@inheritDoc used but') : 'javadoc found no overridden method for an {@inheritDoc}'
assert log.contains('javadoc-no-fork (soliscode-javadoc) on project javadoc-automatic-module-finding-squares') : 'the build did not fail on the Javadoc gate'
assert log.contains('BUILD FAILURE')
