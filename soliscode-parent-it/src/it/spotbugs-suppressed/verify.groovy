// The gate ran on both modules and found nothing: the suppression, the parent's patterns and the generated package were
// left out; the annotation's licence was allowed; and the consumer compiled without a warning (#50).
def log = new File(basedir, 'build.log').text
['dice', 'game'].each {
  assert log.contains("(soliscode-spotbugs) @ $it ---") : "the bug pattern gate did not run on $it"
  assert new File(basedir, "$it/target/spotbugsXml.xml").exists() : "SpotBugs analysed nothing in $it"
}
def analysed = new File(basedir, 'dice/target/spotbugsXml.xml').text
assert analysed.contains('com.h3xstream.findsecbugs') : 'FindSecBugs was not loaded'
assert !analysed.contains('<BugInstance ') : 'a finding was reported'
assert new File(basedir, 'dice/target/generated-sources/license/THIRD-PARTY.txt').text.contains('LGPL-2.1-only') : 'the licence spelling was not merged'
assert !log.contains('Cannot find annotation method') : 'the consumer was warned about the annotation'
assert log.contains('BUILD SUCCESS')
true
