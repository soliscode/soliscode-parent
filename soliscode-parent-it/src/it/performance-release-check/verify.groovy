// The release check passed, naming each module's record, though a test source, a POM and a stamped baseline changed
// after them (design.md, sections 9.2, 12.5 and 12.8)
def log = new File(basedir, 'build.log').text
def check = 'soliscode-performance: release-check: '

['alpha', 'beta'].each { module ->
  assert log =~ /(?m)\[INFO\] ${check}${module}: record ${module}-1 \(2026-01-01T00:00:00Z, commit [0-9a-f]{12}\)$/ : "the check did not name ${module}'s record"
}
assert log.contains("[INFO] ${check}PASSED (2 modules)") : 'the check did not pass'
assert log.contains('BUILD SUCCESS')
true
