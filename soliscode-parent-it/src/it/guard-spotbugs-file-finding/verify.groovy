// The guard refused the child's own filter before SpotBugs ran (#50).
def log = new File(basedir, 'build.log').text
assert log.contains("A file soliscode/spotbugs-exclude.xml in this module or where Maven was started would replace the bug pattern gate's own list") : 'the guard did not refuse the file'
assert !log.contains('(soliscode-spotbugs) @') : 'SpotBugs ran'
assert log.contains('BUILD FAILURE')
true
