// a machine loaded at three times a quarter of its cores throughout: not checked, its allocation bound still checked.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-noisy: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'com.soliscode.it.Bench.alloc[mode=avgt,threads=1]: bound @AllocationBound(bytesPerOp = 1.0): passed') : 'the allocation bound was not checked'
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-noisy: NOT CHECKED \(noisy machine\)$/
assert log.contains('BUILD SUCCESS')
true
