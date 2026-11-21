// The build failed, and on Checkstyle's NPathComplexity alone, at its limit of 500 (#16): nine ifs in a row, 512, are
// reported; two ifs and three chains of four, exactly 500, are not; and no other rule reports anything.
def lines = new File(basedir, 'build.log').readLines()
def findings = lines.findAll { it.startsWith('[ERROR] ') && it =~ /\[[A-Za-z]+\]$/ }
def expected = [
    ['src/main/java/com/soliscode/it/Scores.java', 20, 'NPath Complexity is 512 (max allowed is 500).']
]

expected.each { file, line, message ->
    assert findings.any { it.contains("${file}:${line}:") && it.endsWith("${message} [NPathComplexity]") } :
        "NPathComplexity did not report ${file}:${line} with '${message}'"
}
assert findings.size() == expected.size() :
    "expected only the ${expected.size()} NPathComplexity findings above, found ${findings.size()}: ${findings}"
assert lines.any { it.contains('BUILD FAILURE') }
