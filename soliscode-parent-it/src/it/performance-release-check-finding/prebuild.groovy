// The project a git repository of its own; the host keys; a second commit that changes changed/src/; then each
// module's records, all on the second commit but changed's (design.md, sections 12.2 and 12.5)
evaluate(new File(itLib, 'performance-git.groovy'))
evaluate(new File(itLib, 'performance-records.groovy'))
def first = performanceGit(['rev-parse', 'HEAD']).trim()
new File(basedir, 'changed/src/note.txt').text = 'second\n'
performanceGit(['commit', '-q', '-a', '-m', 'A change to changed/src/ after its record'])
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
return true
