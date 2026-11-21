// The build failed, and on Checkstyle's CyclomaticComplexity alone, at its limit of 15 (#16): the chain of 15 conditions
// and the switch of 15 cases, each 16, are reported (the switch only because each case counts); the chain of 14,
// at 15, is not; and no other rule reports anything.
def lines = new File(basedir, 'build.log').readLines()
def findings = lines.findAll { it.startsWith('[ERROR] ') && it =~ /\[[A-Za-z]+\]$/ }
def expected = [
    ['src/main/java/com/soliscode/it/Codes.java', 20, 'Cyclomatic Complexity is 16 (max allowed is 15).'],
    ['src/main/java/com/soliscode/it/Codes.java', 96, 'Cyclomatic Complexity is 16 (max allowed is 15).']
]

expected.each { file, line, message ->
    assert findings.any { it.contains("${file}:${line}:") && it.endsWith("${message} [CyclomaticComplexity]") } :
        "CyclomaticComplexity did not report ${file}:${line} with '${message}'"
}
assert findings.size() == expected.size() :
    "expected only the ${expected.size()} CyclomaticComplexity findings above, found ${findings.size()}: ${findings}"
assert lines.any { it.contains('BUILD FAILURE') }
