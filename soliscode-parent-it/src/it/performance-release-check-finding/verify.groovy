// The release check failed, naming each module that fails and its step, and passing with its record (design.md,
// sections 9.2 and 12.5)
// Added in #43: two builds, the check, then the check under -P soliscode-merge, refused (categories.md, section 2.4)
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
assert parts[1].contains('BUILD FAILURE')
assert parts[1].contains('refuses a build of a lighter category, -P soliscode-merge') : 'the check ran under -P soliscode-merge'
assert !parts[1].contains('soliscode-performance: release-check: ') : 'the check read records under -P soliscode-merge'
def log = parts[0]
def check = 'soliscode-performance: release-check: '
def make = { module -> "; make a record with: mvn soliscode-performance:run -pl ${module} -am" }
def failed = { module, step, why ->
  def line = log.readLines().find { it.startsWith("[WARNING] ${check}${module}: ") }
  assert line : "the check did not name ${module}"
  assert line.contains(": step ${step}: ") : "${module} failed another step than ${step}: ${line}"
  assert line.contains(why) : "${module}'s step ${step} did not say ${why}: ${line}"
  assert line.endsWith(make(module)) : "${module}'s line did not end with the command that makes a record: ${line}"
}

failed('not-checked', 3, 'the latest full run, not-checked-2, is NOT CHECKED, not PASSED')
failed('voided', 4, 'the run voided-2, after the record voided-1, is FAILED')
failed('changed', 5, 'changed/src/main/resources/note.txt changed, so it is not the release\'s code')
['edited', 'other-run'].each { module ->
  failed("baseline-${module}", 5, "baseline-${module}/src/performance/baselines/host.json changed, and the baseline goal "
    + "did not write it from the run baseline-${module}-1: run the module again, and update its baseline from that run")
}
failed('fixture', 3, 'read the fixtures [raw]')
failed('other-version', 3, 'was made by the plugin 0.0.0-other')
failed('missing-metric', 3, 'was not compared with a baseline for every case and metric')
assert log =~ /(?m)\[INFO\] ${check}passing: record passing-1 \(/ : 'the check did not name passing\'s record'
assert !log.readLines().any { it.startsWith("[WARNING] ${check}passing: ") } : 'passing failed'
assert log.contains("${check}FAILED (8 of 9 modules)") : 'the check did not fail on eight of nine modules'
true
