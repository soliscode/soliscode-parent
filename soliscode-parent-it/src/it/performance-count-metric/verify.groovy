// a scenario case reporting p99 and a count metric, its baseline holding p99 alone: passed, compared for every case and metric, the count never named as missing.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-count-metric: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-count-metric: PASSED$/
assert !log.contains('missing from the baseline')
def run = result()
assert run.outcome.comparedForEveryMetric
assert run.cases[0].metrics.find { it.name == 'gcs' }.verdict == 'recorded'
assert log.contains('BUILD SUCCESS')
true
