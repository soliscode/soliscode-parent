// The coverage gate failed the build on the hand-written benchmark, with the generated classes left out (#11).
def log = new File(basedir, 'build.log').text

def rows = new File(basedir, 'target/site/jacoco/jacoco.csv').readLines().drop(1)
assert rows.size() == 1 && rows[0].startsWith('coverage-generated-finding,com.soliscode.it,GreetingBenchmark,') : "the report measured other classes: ${rows}"
assert log.contains('(soliscode-coverage-check) @ coverage-generated-finding ---') : 'the coverage check did not run'
assert log =~ /Rule violated for bundle coverage-generated-finding: lines covered ratio is 0\.\d+, but expected minimum is 0\.90/ : 'the check did not report the benchmark below the floor'
assert log.contains('Coverage checks have not been met.') : 'the coverage check passed'
assert !log.contains('Rule violated for method') : 'the method rule failed too (#18), so the build did not fail on the line rule alone'
assert log.contains('BUILD FAILURE')
