// one benchmark in AverageTime and SampleTime, its baseline holding the first alone: passed, the SampleTime case named as missing from the baseline.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-modes: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'missing from the baseline: com.soliscode.it.Bench.get[mode=sample,threads=1]; add it with')
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-modes: PASSED$/
def sample = result().cases.find { it.id == 'com.soliscode.it.Bench.get[mode=sample,threads=1]' }
assert sample.metrics*.name == ['score', 'p50', 'p90', 'p99', 'p99.9'] : 'the percentiles were not computed'
assert sample.metrics.find { it.name == 'p99' }.value == 120.0
assert log.contains('BUILD SUCCESS')
true
