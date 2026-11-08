// The build failed, and on the licence gate: license-non-osi's licence is not on the allowed list.
def log = new File(basedir, 'build.log').text

assert log.contains("License: 'SolisCode Test Licence, not OSI-approved' used by 1 dependencies") : 'the gate did not find the licence'
assert log.contains('There are some forbidden licenses used') : 'the build did not fail on the licence gate'
assert !log.contains('All files are up to date, skip goal execution.') : 'the plugin skipped the check (force)'
assert log.contains('BUILD FAILURE')
