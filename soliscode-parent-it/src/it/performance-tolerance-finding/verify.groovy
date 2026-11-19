// a module tolerance past its ceiling, <time>0.30</time>: refused, naming the ceiling, before anything is measured.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-tolerance-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + "configuration error: the module's <tolerances> sets the time tolerance to 0.3, but the gate's ceiling for it is 0.25")
assert !log.contains(gate + 'measured ')
assert log.contains('BUILD FAILURE')
true
