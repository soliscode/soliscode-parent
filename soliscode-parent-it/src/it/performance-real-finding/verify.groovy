// real JMH cases on any machine: a case allocating 1 KiB against a bound of 1.0, and sleep against a factor of 1.0 on spin: failed on the bound, the factor failed or too noisy.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-real-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'failed (bound): com.soliscode.it.Real.allocate[mode=avgt,threads=1] gc.alloc.rate.norm = ') : 'the bound did not fail'
assert log =~ /soliscode-performance: performance-real-finding: (failed \(factor\): com.soliscode.it.Real\.sleep\[mode=avgt,threads=1\] score|com.soliscode.it.Real\.sleep\[mode=avgt,threads=1\]: factor @Factor\(reference = "spin", max = 1\.0\): too noisy)/ : 'the factor was not reported'
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-real-finding: FAILED \(.*bound.*\)$/
assert log.contains('BUILD FAILURE')
true
