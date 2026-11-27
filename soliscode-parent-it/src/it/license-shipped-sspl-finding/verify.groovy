// Added in #19: the build failed on the whole licence gate, since the SSPL is not OSI-approved; the shipped-scope check
// did not run.
def log = new File(basedir, 'build.log').text

assert log.contains("License: 'Server Side Public License, v 1' used by 1 dependencies") : 'the gate did not find the SSPL'
assert log.contains('add-third-party (soliscode-license) on project license-shipped-sspl-finding: There are some forbidden licenses used') : 'the build did not fail on the licence gate'
assert !log.contains('(soliscode-license-shipped) @') : 'the shipped-scope check ran'
assert log.contains('BUILD FAILURE')
