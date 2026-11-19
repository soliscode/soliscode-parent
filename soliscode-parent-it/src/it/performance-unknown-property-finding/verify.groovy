// a switch the gate does not have, -Dsoliscode.performance.skip=true: refused, naming it, so that no misspelt switch passes silently.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-unknown-property-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'configuration error: soliscode-performance:run has no property soliscode.performance.skip: the gate has no switch that turns a check off')
assert !log.contains(gate + 'measured ')
assert log.contains('BUILD FAILURE')
true
