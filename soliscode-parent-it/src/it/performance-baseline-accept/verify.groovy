// a run that failed on its baseline alone, then the baseline goal's accept: the file rewritten, each metric's old and new value printed.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-baseline-accept: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
def builds = log.split(/BUILD FAILURE/)
assert builds.size() == 2 : 'the first build did not fail'
assert builds[0].contains(gate + 'failed (regression): com.soliscode.it.Bench.get[mode=avgt,threads=1] score = 131.0 ns')
def accept = builds[1]
assert accept.contains(gate + 'com.soliscode.it.Bench.get[mode=avgt,threads=1] score: 100.0 -> 131.0 ns') : 'the old and new values were not printed'
assert accept.contains(gate + 'accept: wrote src/performance/baselines/arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5.json from run ')
assert accept.contains('BUILD SUCCESS')
def file = new JsonSlurper().parse(new File(basedir, 'src/performance/baselines/arm64-fixture-cpu-8c-16g-fixture-os-1-jdk25-g1-34e5bcf5.json'))
assert file.cases['com.soliscode.it.Bench.get[mode=avgt,threads=1]'].metrics.score.value == 131.0
assert file.fixtures == ['host', 'machine', 'raw']
true
