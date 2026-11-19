// a file changed after the project's commit: not checked, since the code measured is not the commit's.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-dirty-tree: '
def result = { ->
  def dir = new File(basedir, 'target/soliscode-performance')
  new JsonSlurper().parse(new File(new File(dir, new File(dir, 'latest').text.trim()), 'result.json'))
}
assert log =~ /(?m)\[INFO\] soliscode-performance: performance-dirty-tree: NOT CHECKED \(dirty tree\)$/
assert result().tree.clean == false
assert log.contains('BUILD SUCCESS')
true
