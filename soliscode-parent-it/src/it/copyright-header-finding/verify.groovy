// The build failed, and on the copyright header rule alone (#32): each file whose header is missing or wrong reported
// once, at the first line that does not match, against the header line it does not match; the files with another
// holder and licence, with two Copyright lines and with a range of years not reported; and no other rule reporting
// anything, so that another finding cannot stand in for this one.
def lines = new File(basedir, 'build.log').readLines()
def findings = lines.findAll { it.startsWith('[ERROR] ') && it =~ /\[[A-Za-z]+\]$/ }
def header = findings.findAll { it.endsWith('[CopyrightHeader]') }

def start = "The file must start with the copyright header: '/*', ' * Copyright <year> <holder>', ' * SPDX-License-Identifier: <id>', ' */'"
def comment = '^/\\*$'
def copyright = '^ \\* Copyright \\d{4}(-\\d{4})? \\S.*$'
def spdx = '^ \\* SPDX-License-Identifier: \\S+$'
def expected = [
    ['src/main/java/com/soliscode/it/NoHeader.java', 1, comment],
    ['src/main/java/com/soliscode/it/JavadocHeader.java', 1, comment],
    ['src/main/java/com/soliscode/it/NoCopyright.java', 2, copyright],
    ['src/main/java/com/soliscode/it/NoSpdx.java', 3, spdx],
    ['src/test/java/com/soliscode/it/NoYearTest.java', 2, copyright],
]
expected.each { file, line, pattern ->
    def message = "${start} (this line does not match '${pattern}'). [CopyrightHeader]"
    assert header.count { it.contains("${file}:${line}:") && it.endsWith(message) } == 1 :
        "CopyrightHeader did not report ${file}:${line} once, against '${pattern}'"
}
// A file of fewer than four lines: Checkstyle's header.missing, the same text without a pattern
def tooShort = header.findAll { it.contains('src/main/java/com/soliscode/it/Short.java:') }
assert tooShort.size() == 1 && tooShort[0].endsWith("${start}. [CopyrightHeader]") : "CopyrightHeader did not report Short.java once, as missing: ${tooShort}"
assert header.size() == expected.size() + 1 : "expected ${expected.size() + 1} CopyrightHeader findings, found ${header.size()}: ${header}"
['OtherHolder.java', 'TwoHolders.java', 'YearRange.java', 'package-info.java'].each { file ->
    assert !header.any { it.contains("/${file}:") } : "CopyrightHeader reported ${file}, whose header is valid"
}
assert findings.size() == header.size() : "another rule reported something: ${findings - header}"
assert lines.any { it.contains('BUILD FAILURE') }
