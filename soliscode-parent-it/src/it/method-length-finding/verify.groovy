// The build failed, and on Checkstyle's MethodLength alone, at its limit of 200, in test sources (#16): the helper of
// 201 lines is reported; the one of 200 is not; and no other rule reports anything.
def lines = new File(basedir, 'build.log').readLines()
def findings = lines.findAll { it.startsWith('[ERROR] ') && it =~ /\[[A-Za-z]+\]$/ }
def expected = [
    ['src/test/java/com/soliscode/it/LongHelpersTest.java', 21, 'Method overLimit length is 201 lines (max allowed is 200).']
]

expected.each { file, line, message ->
    assert findings.any { it.contains("${file}:${line}:") && it.endsWith("${message} [MethodLength]") } :
        "MethodLength did not report ${file}:${line} with '${message}'"
}
assert findings.size() == expected.size() :
    "expected only the ${expected.size()} MethodLength findings above, found ${findings.size()}: ${findings}"
assert lines.any { it.contains('BUILD FAILURE') }
