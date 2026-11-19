// a JMH override on the command line: not checked, since an overridden run is never compared.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-overrides: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-overrides: NOT CHECKED \(overrides\)$/
assert result().run.overrides == [forks: '1']
assert log.contains('BUILD SUCCESS')
true
