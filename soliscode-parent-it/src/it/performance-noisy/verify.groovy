// a machine loaded at three times a quarter of its cores throughout: the quiet wait's 30 minutes, then not checked, its allocation bound still checked.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-noisy: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'com.soliscode.it.Bench.alloc[mode=avgt,threads=1]: bound @AllocationBound(bytesPerOp = 1.0): passed') : 'the allocation bound was not checked'
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-noisy: NOT CHECKED \(noisy machine\)$/
// the quiet wait, on the machine fixture's simulated clock, waited its 30 minutes at once, then measured (#27)
assert log.contains(gate + 'waiting for a quiet machine (load 6.000 of 8 cores, a quarter 2.000), 29 of 30 minutes')
assert log.contains(gate + 'the machine stayed noisy for 30 minutes (load 6.000 of 8 cores, a quarter 2.000), so it is measured anyway, and the run is not checked')
assert result().machine.wait.seconds == 1800 && result().machine.wait.reason == 'stayed noisy'
assert log.contains('BUILD SUCCESS')
true
