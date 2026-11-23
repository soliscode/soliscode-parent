// publish-javadoc.sh's build gave the release's Javadoc and ran no test (#35): each test here fails if it runs, so
// a passing build ran none, and the checks below show that the build reached them and that the Javadoc is whole.
def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')

// Surefire was reached and skipped each time: default-test in core and in system-tests, the architecture gate's
// execution in core, and default-test again in the test phase the site's Surefire report forks in each module (the
// root, a pom, binds no Surefire).
def skipped = log.count('Tests are skipped.')
assert skipped == 5 : "Surefire said its tests were skipped $skipped times, not 5"
assert log =~ /--- surefire:[0-9.]+:test \(soliscode-architecture\) @ publish-javadoc-build-core ---/ :
  "the architecture gate's execution was not reached"
for (module in ['core', 'system-tests']) {
  assert log.contains("> [surefire]test @ publish-javadoc-build-$module >>>") :
    "the site's Surefire report forked no test phase in $module"
}
assert !log.contains('Tests run:') : 'a test ran'
for (module in ['core', 'system-tests']) {
  assert !new File(basedir, "$module/target/surefire-reports").exists() : "$module has test reports"
  assert !new File(basedir, "$module/target/jacoco.exec").exists() : "$module has JaCoCo execution data"
}

// The site's Surefire report is there, and counts no test.
def surefire = new File(basedir, 'target/site/en/surefire.html')
assert surefire.exists() : "the site has no Surefire report"
def summary = surefire.text.replaceAll('<[^>]+>', ' ').replaceAll('\\s+', ' ')
assert summary.contains('Tests Errors Failures Skipped Success Rate Time 0 0 0 0 0% 0 s') :
  "the Surefire report's summary is not of no tests: ${summary.find(/Summary.{0,120}/)}"

// The aggregate Javadoc at the root, which the script publishes, is the release's: the build-tools stylesheet,
// MathJax in each page's header, the parent's tags and the copyright line (documentation.md, section 3.2, step 4).
def apidocs = new File(basedir, 'target/site/en/apidocs')
assert new File(apidocs, 'index.html').exists() : 'the site has no aggregate Javadoc'
def used = new File(apidocs, 'resource-files/stylesheet.css')
def unpacked = new File(basedir, 'target/soliscode-build-tools/soliscode/javadoc/stylesheet.css')
assert used.exists() && unpacked.exists() && used.text == unpacked.text : 'the Javadoc does not use the build-tools stylesheet'
def words = new File(apidocs, 'com/soliscode/it/core/Words.html').text
assert words.contains('src="https://cdn.jsdelivr.net/npm/mathjax@3/') : "the Javadoc's pages do not load MathJax"
assert words.contains('API Note:') && words.contains('Complexity:') : "the Javadoc does not render the parent's tags"
def bottom = new File(apidocs, 'index-all.html').readLines().find { it.contains('Copyright') }
assert bottom?.contains('2025') && bottom.contains('Evan Bergstrom') : "the Javadoc has no copyright line: ${bottom}"
true
