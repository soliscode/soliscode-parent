// a case twice its reference, against a factor of 1.2: failed on the factor.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-factor-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'failed (factor): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 200.0 ns, limit 120.0 ns from @Factor(reference = "ref", max = 1.2) against com.soliscode.it.Bench.ref[mode=avgt,threads=1]')
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-factor-finding: FAILED \(factor\)$/
assert log.contains('BUILD FAILURE')
true
