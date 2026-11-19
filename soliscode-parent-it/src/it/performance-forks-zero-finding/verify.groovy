// forks 0 on the command line, which would run a case in the runner's own JVM: refused before anything is measured.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-forks-zero-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'configuration error: the command line\'s overrides set forks 0, which would run every case in the runner\'s own JVM')
assert !log.contains(gate + 'measured ')
assert log.contains('BUILD FAILURE')
true
