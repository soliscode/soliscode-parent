// The build failed, and on the licence gate: license-none's POM names no licence. The plugin lists it as
// having none, then fails on it as the licence 'Unknown license', which is not on the allowed list (it checks
// the list before the missing licences).
def log = new File(basedir, 'build.log').text

assert log.contains('There is 1 dependency with no license') : 'the gate did not find the dependency with no licence'
assert log.contains('com.soliscode.it--license-none--1') : 'the gate did not name license-none'
assert log.contains("License: 'Unknown license' used by 1 dependencies") : 'the gate let the dependency with no licence through'
assert log.contains('There are some forbidden licenses used') : 'the build did not fail on the licence gate'
assert log.contains('BUILD FAILURE')
