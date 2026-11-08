// The build failed, and on Checkstyle's TestMethodName rule in main sources: the underscore name of the
// contract's @Test default method, reported once, by TestMethodName and not by the general MethodName.
def log = new File(basedir, 'build.log').text
def findings = log.readLines().findAll { it.contains('[TestMethodName]') }

assert findings.any { it.contains('src/main/java/com/soliscode/it/GreeterContract.java') && it.contains("'greet_name_returnsGreeting'") } :
    'the build did not fail on TestMethodName for the @Test default method in main code'
assert findings.every { it.contains('must be plain camelCase, with no underscores') } : 'the message does not say what the rule is'
assert findings.size() == 1 : "expected one TestMethodName finding, found ${findings.size()}"
assert !log.contains('[MethodName]') : 'MethodName reported the test method, or another method'
assert log.contains('BUILD FAILURE')
