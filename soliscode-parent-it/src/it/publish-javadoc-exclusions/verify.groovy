// The published Javadoc left out what the child named, and the Javadoc gate still checked it (#37;
// docs/design/reference/documentation.md, section 3.7). The invoker writes both builds to one build.log: the
// publish's, which must pass, then verify, which must fail on the gate.
def log = new File(basedir, 'build.log').text
assert log.count('BUILD SUCCESS') == 1 && log.count('BUILD FAILURE') == 1 : 'the two builds did not end as expected'

// The aggregate Javadoc at the root, which publish-javadoc.sh stores: core's own package, and neither the generated
// package, nor its subpackage, nor test-support's.
def apidocs = new File(basedir, 'target/site/en/apidocs')
assert new File(apidocs, 'index.html').exists() : 'the site has no aggregate Javadoc'
assert new File(apidocs, 'com/soliscode/it/core/Words.html').exists() : 'the aggregate left out core'
assert !new File(apidocs, 'com/soliscode/it/core/artiogen/Codec.html').exists() : 'the aggregate has the generated package'
assert !new File(apidocs, 'com/soliscode/it/core/artiogen/decoder').exists() : 'the aggregate has the generated subpackage'
assert !new File(apidocs, 'com/soliscode/it/support').exists() : 'the aggregate has the test-support module'
def index = new File(apidocs, 'index-all.html').text
['Codec', 'LogonDecoder', 'Fixtures'].each { assert !index.contains(it) : "the aggregate index names $it, which it left out" }
// core's own report leaves the generated package and its subpackage out too, and keeps its own package.
def coreApidocs = new File(basedir, 'core/target/site/en/apidocs')
assert new File(coreApidocs, 'com/soliscode/it/core/Words.html').exists() : "core's own Javadoc report has no Words page"
assert !new File(coreApidocs, 'com/soliscode/it/core/artiogen').exists() : "core's own Javadoc report has the generated package"
// test-support's own report still has its package: only the aggregate leaves the module out.
assert new File(basedir, 'test-support/target/site/en/apidocs/com/soliscode/it/support/Fixtures.html').exists() :
  "test-support's own Javadoc report has no Fixtures page"

// The rest as before (publish-javadoc-build checks the same): the build-tools stylesheet, MathJax in each page's
// header, the parent's tags and the copyright line.
def used = new File(apidocs, 'resource-files/stylesheet.css')
def unpacked = new File(basedir, 'target/soliscode-build-tools/soliscode/javadoc/stylesheet.css')
assert used.exists() && unpacked.exists() && used.text == unpacked.text : 'the Javadoc does not use the build-tools stylesheet'
def words = new File(apidocs, 'com/soliscode/it/core/Words.html').text
assert words.contains('src="https://cdn.jsdelivr.net/npm/mathjax@3/') : "the Javadoc's pages do not load MathJax"
assert words.contains('API Note:') && words.contains('Complexity:') : "the Javadoc does not render the parent's tags"
def bottom = new File(apidocs, 'index-all.html').readLines().find { it.contains('Copyright') }
assert bottom?.contains('2025') && bottom.contains('Evan Bergstrom') : "the Javadoc has no copyright line: ${bottom}"

// verify failed on the Javadoc gate, for the generated subpackage's method with no comment: the gate checks what the
// site leaves out.
assert log =~ /artiogen[\/\\]decoder[\/\\]LogonDecoder\.java:\d+: warning: no comment/ : 'the Javadoc gate did not check the generated subpackage'
assert log =~ /Failed to execute goal org\.apache\.maven\.plugins:maven-javadoc-plugin:[0-9.]+:javadoc-no-fork \(soliscode-javadoc\) on project publish-javadoc-exclusions-core/ :
  "verify did not fail on the Javadoc gate's execution in core"
true
