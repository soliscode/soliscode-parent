// a noisy machine and an allocation bound broken: failed, since failed wins over not checked.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-noisy-failed: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'failed (bound): com.soliscode.it.Bench.alloc[mode=avgt,threads=1] gc.alloc.rate.norm = 24.00 B/op')
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-noisy-failed: FAILED \(bound\)$/
assert result().outcome.notChecked == ['noisy machine']
assert log.contains('BUILD FAILURE')
true
