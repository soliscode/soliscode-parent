// a fixture property without the fixtures jar as the plugin's dependency: refused, since a module's run reads its real host, machine and runner.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-fixtures-finding: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log.contains(gate + 'the fixture properties [soliscode.performance.fixture.raw] need the fixtures jar, soliscode-performance-fixtures, as the plugin\'s dependency')
assert log.contains('BUILD FAILURE')
true
