// real JMH cases on a quiet machine (the machine state alone a fixture): noop's allocation bound met, spin's factor against sleep met, passed or not checked for too-noisy cases alone.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-real: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'com.soliscode.it.Real.noop[mode=avgt,threads=1]: bound @AllocationBound(bytesPerOp = 0.5): passed') : 'the bound was not met'
assert log =~ /soliscode-performance: performance-real: com.soliscode.it.Real\.spin\[mode=avgt,threads=1\]: factor @Factor\(reference = "sleep", max = 0\.5\): (passed|too noisy)/ : 'the factor was not judged'
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-real: (PASSED|NOT CHECKED \(too noisy: \d+ cases?\))$/ : 'the run neither passed nor was too noisy alone'
assert log.contains('BUILD SUCCESS')
true
