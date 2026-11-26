// The integration test ran, and passed, and the coverage gate failed: what only it covers did not count
// (categories.md, section 3).
def log = new File(basedir, 'build.log').text
assert log.contains('FarewellIT') : 'the integration test did not run'
def failsafe = new File(basedir, 'target/failsafe-reports/failsafe-summary.xml')
assert failsafe.exists() && failsafe.text.contains('<completed>1</completed>') && failsafe.text.contains('<failures>0</failures>') : 'the integration test did not pass'
assert log =~ /Rule violated for bundle integration-test-coverage-finding: lines covered ratio is 0\.\d+, but expected minimum is 0\.90/ : 'the coverage gate did not fail on the line rule'
assert log.contains('BUILD FAILURE')
true
