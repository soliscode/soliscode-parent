// The build wrote a timestamp on each line, and the plugin's timing tool made its report from the log: each gate the
// full suite runs, with a time (categories.md, section 5).
def log = new File(basedir, 'build.log')
assert log.text =~ /(?m)^\d{4}-\d{2}-\d{2}-\d{2}:\d{2}:\d{2}\.\d{3}(?:Z|[+-]\d{2}:\d{2}) \[INFO\] BUILD SUCCESS$/ : 'the log has no timestamps'
def out = new File(basedir, 'target/timings.md')
def process = ['python3', '-I', timingTool, 'report', log.path, '--category', 'pre-release', '--out', out.path].execute()
def output = process.text
assert process.waitFor() == 0 : "the timing tool failed: ${output}${process.err.text}"
def report = out.text
assert report.contains('- Category: pre-release')
assert report =~ /- Total: [\d.]+ s \(Maven's Total time\)/ : "the report has no total: ${report}"
['Gate guard', 'Enforcer', 'Checkstyle', 'Licences', 'Compile, with ErrorProne and NullAway where on', 'Unit tests',
 'Architecture', 'Integration tests', 'Coverage', 'Javadoc'].each { gate ->
  assert report =~ /(?m)^\| \Q${gate}\E \| [\d.]+ s \| \d+% \|$/ : "the report has no time for ${gate}: ${report}"
}
assert report.contains('| timing-report |') : 'the report has no module'
true
