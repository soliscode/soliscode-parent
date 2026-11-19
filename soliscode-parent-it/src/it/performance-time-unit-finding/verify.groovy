// a baseline entry of 100 ns/op, and the case now 0.2 us/op under @OutputTimeUnit(MICROSECONDS), in both measurements: failed, the regression shown in ns, 200 against a limit of 110.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-time-unit-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'failed (regression): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 200.0 ns, limit 110.0 ns from its baseline')
def metric = result().cases[0].metrics[0]
assert metric.sourceUnit == 'us/op' && metric.unit == 'ns' && metric.value == 200.0 && metric.baseline == 100.0
assert log.contains('BUILD FAILURE')
true
