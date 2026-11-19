// a run with no baseline for its host key: passed, saying no regression was checked, with the command that records one.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-no-baseline: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'no baseline for host arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5: no regression was checked; record one from a passed full run on a clean tree with mvn soliscode-performance:baseline -pl . -Dsoliscode.performance.baseline=record')
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-no-baseline: PASSED$/
assert !result().outcome.comparedWithBaseline
assert log.contains('BUILD SUCCESS')
true
