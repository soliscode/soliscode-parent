// the host-key goal and a real run name the same key, every factor of it read on this machine (design.md, 12.4).
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def module = 'performance-host-key'
def gate = new File(basedir, 'target/soliscode-performance')
def hostKey = new JsonSlurper().parse(new File(gate, 'host-key.json'))
def result = new JsonSlurper().parse(new File(new File(gate, new File(gate, 'latest').text.trim()), 'result.json'))

assert log.contains("soliscode-performance: $module: host key ${hostKey.key}") : 'host-key did not log the key'
assert hostKey.key == result.host.key : "host-key named ${hostKey.key}, the run ${result.host.key}"
assert hostKey.factors == result.host.factors
// every factor present; known where this machine has its source (a rolling Linux has no VERSION_ID, so its
// os.version is unknown, as design.md 12.4 says; on macOS every one is known)
['cpu.arch', 'cpu.model', 'cpu.logical', 'cpu.physical', 'memory', 'os.name', 'os.version', 'jvm.vendor',
 'jvm.feature', 'jvm.gc'].each { factor ->
  assert hostKey.factors[factor] : "the factor $factor is missing"
  assert hostKey.factors[factor] != 'unknown' || (factor == 'os.version' && hostKey.factors['os.name'] != 'macos') : "the factor $factor was not read"
}
assert hostKey.factors['jvm.options'] == '-Xmx256m'
assert hostKey.factors['cpu.set'] == 'none'
assert hostKey.key ==~ /[a-z0-9]+(-[a-z0-9]+)*-[0-9a-f]{8}/
assert hostKey.recorded.container && hostKey.recorded['jvm.version'] != 'unknown'
assert !log.contains('BUILD FAILURE')
true
