// The build failed, and on Checkstyle's method-name rules in test sources: both underscore test-method names,
// the one under @Test and the one under the qualified @org.junit.jupiter.api.Test, each reported once by
// TestMethodName; and the underscore helper, which is not a test, reported once by MethodName, which is no
// longer off under src/test.
def lines = new File(basedir, 'build.log').readLines()
def tests = lines.findAll { it.contains('[TestMethodName]') }
def others = lines.findAll { it.contains('[MethodName]') }

assert tests.any { it.contains('src/test/java/com/soliscode/it/GreeterTest.java') && it.contains("'greet_name_returnsGreeting'") } :
    'the build did not fail on TestMethodName for the @Test method'
assert tests.any { it.contains("'greet_otherName_returnsGreeting'") } :
    'the build did not fail on TestMethodName for the @org.junit.jupiter.api.Test method'
assert tests.every { it.contains('must be plain camelCase, with no underscores') } : 'the message does not say what the rule is'
assert tests.size() == 2 : "expected two TestMethodName findings, found ${tests.size()}"

assert others.size() == 1 : "expected one MethodName finding, the helper's, found ${others.size()}"
assert others[0].contains('src/test/java/com/soliscode/it/GreeterTest.java') && others[0].contains("'greet_helper'") :
    'MethodName did not report the helper in test code'
assert others[0].contains('must be camelCase.')
assert lines.any { it.contains('BUILD FAILURE') }
