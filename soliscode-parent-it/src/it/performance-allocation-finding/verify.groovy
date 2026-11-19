// a case allocating 24 B/op against a bound of 1.0, and a case whose allocation metric is missing: failed, naming both.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-allocation-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'failed (bound): com.soliscode.it.Bench.alloc[mode=avgt,threads=1] gc.alloc.rate.norm = 24.00 B/op, limit 1.000 B/op from @AllocationBound(bytesPerOp = 1.0)')
assert log.contains(gate + 'failed (bound): the case com.soliscode.it.Bench.missing[mode=avgt,threads=1] has no metric gc.alloc.rate.norm, which its bound @AllocationBound(bytesPerOp = 1.0) needs: a missing metric fails')
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-allocation-finding: FAILED \(bound\)$/
assert log.contains('BUILD FAILURE')
true
