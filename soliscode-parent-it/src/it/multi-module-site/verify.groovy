// The site gives each module its own coverage, from the tests the site ran, and the root none (#6).
def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')

// A module's JaCoCo report: the CSV's rows, without its header, as CLASS -> [LINE_MISSED, LINE_COVERED]
def lines = { String module ->
  def csv = new File(basedir, "$module/target/site/en/jacoco/jacoco.csv")
  assert csv.exists() : "the site of $module has no JaCoCo report"
  def rows = csv.readLines().drop(1).collect { it.split(',') }
  rows.collectEntries { [(it[2]): [it[7] as int, it[8] as int]] }
}

// core: Words alone. Its test runs upper and not lower; app's test runs lower, and does not count here.
// core sets jacoco.dataFile elsewhere, so these counts also show the report reads target/jacoco.exec.
assert lines('core') == [Words: [1, 1]] : "core's report: ${lines('core')}"
// app: Quiet alone, all three lines run; core's Words, which app's test also runs, is not in it.
assert lines('app') == [Quiet: [0, 3]] : "app's report: ${lines('app')}"

// The root has no tests and no classes, so no coverage report; report-aggregate is gone everywhere.
assert !new File(basedir, 'target/site/en/jacoco').exists() : 'the root has a JaCoCo report'
for (module in ['.', 'core', 'app']) {
  assert !new File(basedir, "$module/target/site/en/jacoco-aggregate").exists() : "$module has a JaCoCo Aggregate report"
}
