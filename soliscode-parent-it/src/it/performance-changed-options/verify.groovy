// a case whose baseline entry was taken under -XX:+UseSerialGC, now under @Fork(jvmArgsAppend = "-XX:+UseParallelGC"), and a scenario case whose baseline lacks its new p99: passed, not compared for every case and metric, the changed case and the missing metric named.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-changed-options: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'changed from the baseline: com.soliscode.it.Bench.get[mode=avgt,threads=1] was measured under other JVM options or another collector, so it was not compared')
assert log.contains(gate + 'missing from the baseline: feed[] p99; add it with')
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-changed-options: PASSED$/
def run = result()
assert run.outcome.changedFromBaseline == ['com.soliscode.it.Bench.get[mode=avgt,threads=1]'] && !run.outcome.comparedForEveryMetric
assert run.cases[0].jvmOptions == ['-XX:+UseParallelGC']
assert log.contains('BUILD SUCCESS')
true
