// Every gate ran, on the child's code, and passed.
def log = new File(basedir, 'build.log').text

assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run'
assert log.contains('Tests run: 1, Failures: 0') : 'the test did not run'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
assert new File(basedir, 'target/reports/apidocs/index.html').exists() : 'Javadoc did not run'
assert new File(basedir, 'target/site/en/checkstyle.html').exists() : 'the site has no Checkstyle report'
assert log.contains('BUILD SUCCESS')

// The site's Javadoc uses the stylesheet unpacked from soliscode-build-tools, not javadoc's own.
def unpacked = new File(basedir, 'target/soliscode-build-tools/soliscode/javadoc/stylesheet.css')
def used = new File(basedir, 'target/site/en/apidocs/resource-files/stylesheet.css')
assert unpacked.exists() : 'soliscode-build-tools was not unpacked at pre-site'
assert used.exists() : 'the site has no Javadoc'
assert used.text == unpacked.text : 'the site Javadoc does not use the soliscode-build-tools stylesheet'
