// a case missing from the baseline and a stale entry in it: passed, both named, not compared for every case.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-baseline-cases: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'missing from the baseline: com.soliscode.it.Bench.added[mode=avgt,threads=1]; add it with mvn soliscode-performance:baseline -pl . -Dsoliscode.performance.baseline=update')
assert log.contains(gate + 'stale in the baseline: com.soliscode.it.Bench.gone[mode=avgt,threads=1]; remove it with')
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-baseline-cases: PASSED$/
def run = result()
assert run.outcome.missingFromBaseline == ['com.soliscode.it.Bench.added[mode=avgt,threads=1]'] && run.outcome.staleInBaseline == ['com.soliscode.it.Bench.gone[mode=avgt,threads=1]']
assert !run.outcome.comparedForEveryMetric
assert log.contains('BUILD SUCCESS')
true
