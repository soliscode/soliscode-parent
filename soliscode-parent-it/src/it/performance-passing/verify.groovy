// a run within its baseline, on fixtures: passed, compared for every case and metric, with its result, report and CSV.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-passing: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains("--- enforcer:3.7.0:enforce (soliscode-guard-performance) @ performance-passing ---") : 'the guard did not run'
assert log.contains(gate + 'this run reads the fixtures [host, machine, raw]') : 'the fixtures were not named'
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-passing: PASSED$/ : 'the run did not pass'
assert !log.contains(gate + 'no baseline') : 'the baseline was not found'
def run = result()
assert run.outcome.comparedWithBaseline && run.outcome.comparedForEveryMetric : 'not compared for every metric'
assert run.host.key == 'arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5'
assert run.cases[0].metrics[0].baseline == 100.0 && run.cases[0].metrics[0].verdict == 'passed'
def out = new File(basedir, 'target/soliscode-performance/' + run.run.id)
assert new File(out, 'report.md').text.startsWith('# soliscode-performance: performance-passing\n\n**PASSED**')
assert new File(out, 'result.csv').readLines()[1].startsWith('"com.soliscode.it.Bench.get[mode=avgt,threads=1]","score",time,"ns",102.0,')
assert log.contains('BUILD SUCCESS')
true
