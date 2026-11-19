// the A/B comparison (#29, design.md, section 12.6): quiet against slow ends FAILED on work's score, quiet against
// flaky NOT MEASURED, each A B A B, both keys in each report, and no run record, latest or baseline written.
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def prefix = 'soliscode-performance: performance-compare: '
assert (log =~ /BUILD (SUCCESS|FAILURE)/).collect { it[1] } == ['SUCCESS', 'SUCCESS'] : 'a comparison is a report: both end in success'
def builds = log.split(/BUILD SUCCESS/)

// each invocation's rounds, A B A B
['slow', 'flaky'].eachWithIndex { b, i ->
  def rounds = builds[i].readLines().findAll { it ==~ /\[INFO\] soliscode-performance: performance-compare: round \d+: \w+/ }
    .collect { it.replaceAll(/.*round /, '') }
  assert rounds == ["1: quiet", "1: $b", "2: quiet", "2: $b", "3: quiet", "3: $b"].collect { it.toString() } : "rounds of $b: $rounds"
}
assert builds[0] =~ /(?m)\[WARNING\] soliscode-performance: performance-compare: compare quiet vs slow: FAILED \(\d+ metrics?\)$/ : 'quiet vs slow did not fail'
assert builds[0] =~ /com\.soliscode\.it\.Compared\.work\[mode=avgt,threads=1\] \(jmh\) score: quiet [^,]+, slow [^:]+: failed/ : 'work did not fail'
assert builds[1] =~ /(?m)\[WARNING\] soliscode-performance: performance-compare: compare quiet vs flaky: NOT MEASURED \(\d+ metrics?\)$/ : 'quiet vs flaky was measured'
assert builds[1].contains(prefix + 'round 2: flaky did not complete') : 'the incomplete run was not reported'

def compare = new File(basedir, 'target/soliscode-performance/compare')
def reports = compare.listFiles().findAll { it.isDirectory() }.sort { it.name }
assert reports*.name.collect { it.replaceAll(/-\d{8}T.*/, '') }.sort() == ['quiet-vs-flaky', 'quiet-vs-slow']
reports.each { dir ->
  def json = new JsonSlurper().parse(new File(dir, 'comparison.json'))
  assert json.configurations.size() == 2 && json.configurations[0].hostKey && json.configurations[1].hostKey
  def report = new File(dir, 'report.md').text
  json.configurations.each { assert report.contains(it.hostKey) : "the report lacks ${it.id}'s key" }
  assert report.trim().endsWith('**') && report.contains('**Verdict: compare ')
}
def slow = reports.find { it.name.startsWith('quiet-vs-slow') }
def slowJson = new JsonSlurper().parse(new File(slow, 'comparison.json'))
assert slowJson.configurations[1].factors['project.slow'] == 'on' && !slowJson.configurations[0].factors['project.slow']
assert slowJson.verdict == 'FAILED'
// slow froze and resumed once in each fork's measurement, in that order, between its start and stop
def calls = new File(slow, 'scratch/slow/calls.log').readLines().collect { it.split(' ')[0] }
assert calls == ['start', 'freeze', 'resume', 'freeze', 'resume', 'stop'] * 3 : "slow's calls: $calls"
def flaky = new JsonSlurper().parse(new File(reports.find { it.name.startsWith('quiet-vs-flaky') }, 'comparison.json'))
assert flaky.verdict == 'NOT MEASURED'
assert flaky.configurations[1].launches[1].completed == false && flaky.configurations[1].launches[1].error.contains('the second start fails')
assert new File(reports.find { it.name.startsWith('quiet-vs-flaky') }, 'report.md').text.contains('- Incomplete: flaky, round 2:')

// nothing of the gate's: no run record in the project's own .git, no latest, no result, no baseline
assert !new File(basedir, '.git/soliscode').exists() : 'a run record was written'
assert new File(basedir, 'target/soliscode-performance').list().toList() == ['compare']
assert !new File(basedir, 'src/performance').exists()
true
