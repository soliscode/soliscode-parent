// The project a git repository of its own; the host keys; a second commit that changes changed/src/main/; since #33, a
// third that adds a baseline to baseline-edited and baseline-other-run, the first stamped from its run then edited, the
// second stamped from another run; then each module's records, on HEAD but changed's, on the first commit, and the two
// baseline modules', on the second (design.md, sections 12.2, 12.5 and 12.8)
evaluate(new File(itLib, 'performance-git.groovy'))
evaluate(new File(itLib, 'performance-records.groovy'))
def first = performanceGit(['rev-parse', 'HEAD']).trim()
new File(basedir, 'changed/src/main/resources/note.txt').text = 'second\n'
performanceGit(['commit', '-q', '-a', '-m', 'A change to changed/src/main/ after its record'])
def second = performanceGit(['rev-parse', 'HEAD']).trim()
def baseline = { module -> 'baseline-' + module + '/src/performance/baselines/host.json' }
['edited', 'other-run'].each { module ->
  def file = new File(basedir, baseline(module))
  file.parentFile.mkdirs()
  file.text = '{}\n'
}
performanceStamp('baseline-edited', 'baseline-edited-1', baseline('edited'))
new File(basedir, baseline('edited')).text = '{"edited": true}\n'
performanceStamp('baseline-other-run', 'another-run', baseline('other-run'))
performanceGit(['add', '-A'])
performanceGit(['commit', '-q', '-m', 'Two baselines after their records'])
def later = [start: '2026-01-02T00:00:00Z', end: '2026-01-02T00:01:00Z']
performanceRecord('passing', [:])
performanceRecord('not-checked', [:])
performanceRecord('not-checked', later + [id: 'not-checked-2', outcome: 'NOT CHECKED', comparedForEveryMetric: false])
performanceRecord('voided', [:])
performanceRecord('voided', later + [id: 'voided-2', filtered: true, outcome: 'FAILED', comparedForEveryMetric: false])
performanceRecord('changed', [commit: first])
performanceRecord('fixture', [fixtures: ['raw']])
performanceRecord('other-version', [plugin: '0.0.0-other'])
performanceRecord('missing-metric', [comparedForEveryMetric: false])
performanceRecord('baseline-edited', [commit: second])
performanceRecord('baseline-other-run', [commit: second])
return true
