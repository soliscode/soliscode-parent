// The build failed on the coverage check's method rule (#18), on the one method over its limit, and not on its line rule.
def log = new File(basedir, 'build.log').text

assert log.contains('Rule violated for method com.soliscode.it.Grader.letter(int): complexity missed count is 4, but expected maximum is 3') : 'the method rule did not report letter, by its counter and the limit 3'
def methods = log.readLines().findAll { it.contains('Rule violated for method') }
assert methods.size() == 1 : "the method rule reported other methods than letter: ${methods}"
assert !log.contains('Rule violated for bundle') : 'the line rule failed too'
assert log.contains('Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (soliscode-coverage-check)') : 'the build did not fail on the coverage check'
assert log.contains('Coverage checks have not been met.')
assert log.contains('BUILD FAILURE')

// The two methods at the limit are at it, so that a limit of 2, or a check that fails at 3, reports them
def factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
factory.setFeature('http://apache.org/xml/features/nonvalidating/load-external-dtd', false)
def methods3 = factory.newDocumentBuilder().parse(new File(basedir, 'target/site/jacoco/jacoco.xml')).getElementsByTagName('method')
def missed = { name ->
    def method = (0..<methods3.length).collect { methods3.item(it) }.find { it.getAttribute('name') == name }
    def counters = method.getElementsByTagName('counter')
    (0..<counters.length).collect { counters.item(it) }.find { it.getAttribute('type') == 'COMPLEXITY' }.getAttribute('missed')
}
assert missed('band') == '3' : "band misses ${missed('band')}, not 3"
assert missed('grade') == '3' : "grade misses ${missed('grade')}, not 3"
assert missed('letter') == '4' : "letter misses ${missed('letter')}, not 4"

// The report at verify ran before the check
assert new File(basedir, 'target/site/jacoco/jacoco.csv').exists() : 'the verify report did not run'
