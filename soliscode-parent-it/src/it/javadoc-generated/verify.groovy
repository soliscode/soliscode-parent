// JMH's annotation processor ran and wrote undocumented classes, and the Javadoc gate passed: it checked the
// benchmark, and left the generated classes out (#9).
def log = new File(basedir, 'build.log').text

def generated = new File(basedir, 'target/generated-sources/annotations/com/soliscode/it/jmh_generated')
assert generated.isDirectory() && generated.list().length > 0 : 'JMH wrote no classes: the processor did not run'
assert new File(basedir, 'target/classes/com/soliscode/it/jmh_generated').isDirectory() : 'the generated classes were not compiled'

assert log.contains('--- javadoc:') && log.contains('(soliscode-javadoc) @ javadoc-generated ---') : 'the Javadoc gate did not run'
assert new File(basedir, 'target/reports/apidocs/com/soliscode/it/GreetingBenchmark.html').exists() : 'the gate did not document the benchmark'
assert !new File(basedir, 'target/reports/apidocs/com/soliscode/it/jmh_generated').exists() : 'the gate documented the generated classes'
assert !(log =~ /jmh_generated\/\S+\.java:\d+: (warning|error):/) : 'the gate reported a generated class'
assert !(log =~ /\.java:\d+: warning:/) : 'Javadoc reported a warning'
assert log.contains('BUILD SUCCESS')
