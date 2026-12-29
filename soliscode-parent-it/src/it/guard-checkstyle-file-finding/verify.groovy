// The guard refused the child's own rules file before Checkstyle ran (#50).
def log = new File(basedir, 'build.log').text
assert log.contains("A file soliscode/checkstyle.xml in this module, in a parent project's directory or where Maven was started would replace the Checkstyle gate's shared rules") : 'the guard did not refuse the file'
assert !log.contains('(soliscode-checkstyle) @') : 'Checkstyle ran'
assert log.contains('BUILD FAILURE')
true
