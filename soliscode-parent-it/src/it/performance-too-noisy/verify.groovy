// one case's error over its tolerance, another regressed in both measurements: failed on the other, the first reported too noisy.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-too-noisy: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'too noisy: com.soliscode.it.Bench.noise[mode=avgt,threads=1]: its error is over its tolerance or it has too few samples, so it was not compared')
assert log.contains(gate + 'failed (regression): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 131.0 ns')
assert !log.contains('failed (regression): com.soliscode.it.Bench.noise[mode=avgt,threads=1]')
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-too-noisy: FAILED \(regression\)$/
assert result().outcome.tooNoisy == ['com.soliscode.it.Bench.noise[mode=avgt,threads=1]']
assert log.contains('BUILD FAILURE')
true
