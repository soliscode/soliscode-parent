// The gate ran with the parent's rules, and the child's own execution ran with its own rules beside it.
def log = new File(basedir, 'build.log').text

assert log.contains('--- checkstyle:3.6.0:check (soliscode-checkstyle) @ checkstyle-own-execution ---') : 'the gate did not run'
assert log.contains('--- checkstyle:3.6.0:check (validate) @ checkstyle-own-execution ---') : 'the child\'s execution did not run'
assert log.contains('Venue rule: a greeting') : 'the child\'s execution did not use its own rules'
assert log.contains('You have 0 Checkstyle violations.') : 'the gate did not pass with the parent\'s rules'
assert log.contains('BUILD SUCCESS')
