// SpotBugs read the shared filter, not the one in config, and failed on both findings (#50).
def log = new File(basedir, 'build.log').text
assert log.contains('(soliscode-spotbugs) on project spotbugs-filter-directory-finding: failed with 2 bugs and 0 errors') : 'the build did not fail on the two findings'
assert !new File(basedir, 'config/.flattened-pom.xml').exists() : 'the property moved the POM file'
true
