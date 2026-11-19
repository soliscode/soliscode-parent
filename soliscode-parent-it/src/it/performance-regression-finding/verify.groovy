// a case 30% slower than its baseline, in both measurements: failed, naming the case, the metric, its value, the limit, the baseline file and the command that re-runs the case.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-regression-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 're-measuring com.soliscode.it.Bench.get, which regressed') : 'the case was not re-measured'
assert log.contains(gate + "failed (regression): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 131.0 ns, limit 110.0 ns from its baseline src/performance/baselines/arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5.json; re-run it alone: mvn soliscode-performance:run -pl . -am -Dsoliscode.performance.include='^com\\.soliscode\\.it\\.Bench\\.get\$'")
assert log =~ /(?m)\[WARNING\] soliscode-performance: performance-regression-finding: FAILED \(regression\)$/
def run = result()
assert run.cases[0].remeasured[0].value == 131.0 : 'the second measurement was not kept'
assert log.contains('BUILD FAILURE')
true
