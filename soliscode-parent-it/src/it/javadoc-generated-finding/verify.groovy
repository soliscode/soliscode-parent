// The build failed on Javadoc, on the one finding in the hand-written code, and on none in JMH's generated
// classes, which the gate leaves out (#9).
def log = new File(basedir, 'build.log').text

assert new File(basedir, 'target/generated-sources/annotations/com/soliscode/it/jmh_generated').isDirectory() : 'JMH wrote no classes: the processor did not run'
assert log =~ /src\/main\/java\/com\/soliscode\/it\/GreetingBenchmark\.java:\d+: warning: no comment/ : 'the gate did not report the method with no comment'
assert !(log =~ /jmh_generated\/\S+\.java:\d+: (warning|error):/) : 'the gate reported a generated class'
assert log.contains('javadoc-no-fork (soliscode-javadoc) on project javadoc-generated-finding') : 'the build did not fail on the Javadoc gate'
assert log.contains('BUILD FAILURE')
