// Every gate ran, on the child's code, and passed.
def log = new File(basedir, 'build.log').text

assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run'
assert log.contains('Tests run: 1, Failures: 0') : 'the test did not run'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
// Added in #43: the untagged integration test ran, through the parent's Failsafe, and passed
def failsafe = new File(basedir, 'target/failsafe-reports/failsafe-summary.xml')
assert log.contains('(soliscode-integration-test) @ passing') : 'the integration tests did not run'
assert failsafe.exists() && failsafe.text.contains('<completed>1</completed>') && failsafe.text.contains('<failures>0</failures>') : 'GreeterIT did not run, or failed'
// The architecture gate ran its eight rules on this project's classes, and each passed (#17)
def architecture = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert architecture.exists() : 'the architecture gate did not run'
assert architecture.text.contains('tests="8" errors="0" skipped="0" failures="0"') : 'the architecture gate did not run its eight rules, or one failed'
assert new File(basedir, 'target/reports/apidocs/index.html').exists() : 'Javadoc did not run'
// Added in #48: the mutation gate ran in full, after the coverage check, and passed at this project's minimum
def mutation = log.indexOf('(soliscode-mutation) @ passing ---')
assert mutation > log.indexOf('All coverage checks have been met.') : 'the mutation gate did not run, or not last'
assert log.contains('mutastic: PASS') && log.contains('score 100.0% (threshold 100)') : 'the mutation gate did not pass at 100'
// Added in #50: the dependency and the bug pattern gates ran, and passed
assert log.contains('(soliscode-dependency-analysis) @ passing ---') && log.contains('No dependency problems found') : 'the dependency gate did not run, or not pass'
assert log.contains('(soliscode-spotbugs) @ passing ---') && log.contains('BugInstance size is 0') : 'the bug pattern gate did not run, or not pass'
assert new File(basedir, 'target/spotbugsXml.xml').text.contains('com.h3xstream.findsecbugs') : 'SpotBugs ran without FindSecBugs'
// Added in #51: the API compatibility gate, with no release to compare with. Since #52 Maven's download lines may come
// between, as they do when this project is the first to use the plugin, on an empty test repository.
assert log =~ /\(soliscode-api-compatibility\) @ passing ---\s+(?:\[INFO\] Download(?:ing|ed) [^\n]*\s+)*+\[INFO\] japicmp skipped/ : 'the API compatibility gate was not reached, or not skipped for none'
assert new File(basedir, 'target/site/en/checkstyle.html').exists() : 'the site has no Checkstyle report'
assert log.contains('BUILD SUCCESS')

// The licence gate ran and allowed every dependency: each managed library, in the list it writes.
assert log.contains('--- license:2.6.0:add-third-party (soliscode-license) @ passing ---') : 'the licence gate did not run'
def thirdParty = new File(basedir, 'target/generated-sources/license/THIRD-PARTY.txt')
assert thirdParty.exists() : 'the licence gate wrote no THIRD-PARTY.txt'
['org.junit.jupiter:junit-jupiter-api:', 'org.apache.commons:commons-lang3:', 'org.apache.commons:commons-math3:',
 'one.util:streamex:', 'org.jspecify:jspecify:', 'org.assertj:assertj-core:', 'org.opentest4j:opentest4j:',
 'org.hdrhistogram:HdrHistogram:'].each {
  assert thirdParty.text.contains(it) : "the licence gate did not check $it"
}
// HdrHistogram's POM names CC0 and BSD-2-Clause; the gate allows it on BSD-2-Clause, which its line lists (#31)
def hdrHistogram = thirdParty.readLines().find { it.contains('(org.hdrhistogram:HdrHistogram:') }
assert hdrHistogram?.contains('(BSD-2-Clause)') : "HdrHistogram was not listed under BSD-2-Clause: $hdrHistogram"
assert !new File(basedir, 'target/classes/THIRD-PARTY.txt').exists() : 'THIRD-PARTY.txt went into the jar'
// Added in #19: the shipped-scope check ran too, and its list stayed out of the jar
assert log.contains('--- license:2.6.0:add-third-party (soliscode-license-shipped) @ passing ---') : 'the shipped-scope check did not run'
assert new File(basedir, 'target/generated-sources/license/THIRD-PARTY-shipped.txt').exists() : 'the shipped-scope check wrote no THIRD-PARTY-shipped.txt'
assert !new File(basedir, 'target/classes/THIRD-PARTY-shipped.txt').exists() : 'THIRD-PARTY-shipped.txt went into the jar'

// The site's Javadoc uses the stylesheet unpacked from soliscode-build-tools, not javadoc's own.
def unpacked = new File(basedir, 'target/soliscode-build-tools/soliscode/javadoc/stylesheet.css')
def used = new File(basedir, 'target/site/en/apidocs/resource-files/stylesheet.css')
assert unpacked.exists() : 'soliscode-build-tools was not unpacked at pre-site'
assert used.exists() : 'the site has no Javadoc'
assert used.text == unpacked.text : 'the site Javadoc does not use the soliscode-build-tools stylesheet'

// The site's JaCoCo report is the module's own coverage, the same as the report verify wrote (#6).
def siteCsv = new File(basedir, 'target/site/en/jacoco/jacoco.csv')
def verifyCsv = new File(basedir, 'target/site/jacoco/jacoco.csv')
assert siteCsv.exists() : 'the site has no JaCoCo report'
assert verifyCsv.exists() : 'verify wrote no JaCoCo report'
def greeter = siteCsv.readLines().find { it.startsWith('passing,com.soliscode.it,Greeter,') }
assert greeter : 'the site JaCoCo report does not list Greeter'
assert (greeter.split(',')[8] as int) > 0 : 'the site JaCoCo report shows no lines of Greeter covered'
assert siteCsv.text == verifyCsv.text : 'the site JaCoCo report differs from the verify report'
assert !new File(basedir, 'target/site/en/jacoco-aggregate').exists() : 'the site still has a JaCoCo Aggregate report'

// The Javadoc names the copyright holder from the parent's <organization>, with the first year alone (#32): the
// default bottom ended its range at the build's timestamp, 1980.
['target/reports/apidocs/index-all.html', 'target/site/en/apidocs/index-all.html'].each { path ->
  def page = new File(basedir, path)
  assert page.exists() : "no ${path}"
  def bottom = page.readLines().find { it.contains('Copyright') }
  assert bottom?.contains('2025') && bottom.contains('Evan Bergstrom') : "${path} does not name the holder: ${bottom}"
  assert !bottom.contains('1980') && !bottom.contains('&#x2013;') : "${path} prints a range: ${bottom}"
}
true
