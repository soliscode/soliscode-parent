// The gate's prefix resolved from a root without .performance; run with -pl bench alone it named lib stale, since
// its classes came from the repository and not this build; run with -am it built lib and named none (#25).
def log = new File(basedir, 'build.log').text
def builds = log.split(/\[INFO\] BUILD SUCCESS/)
assert builds.size() == 4 : "expected three successful builds, found ${builds.size() - 1}"
def (install, alone, withLib) = [builds[0], builds[1], builds[2]]
def lib = 'com.soliscode.it:performance-stale-module-lib'
def stale = "soliscode-performance: performance-stale-module-bench: stale module $lib: its classes are not this build's"

assert install.contains('--- install:') : 'the first build did not install the modules'

assert alone.contains(stale) : 'the gate did not name lib stale when run with -pl bench alone'
assert !alone.contains('@ performance-stale-module-lib ---') : 'lib was built in the run with -pl bench alone'
assert alone.contains('soliscode-performance: performance-stale-module-bench: measured 1 cases') : 'the gate did not measure bench'

assert withLib.contains('@ performance-stale-module-lib ---') : 'lib was not built with -am'
assert withLib.contains('soliscode-performance: performance-stale-module-lib: no .performance file, so the gate does not run on this module') : 'the gate did not skip lib'
assert withLib.contains('soliscode-performance: performance-stale-module: no .performance file') : 'the gate did not skip the root'
assert !withLib.contains('stale module') : 'the gate named a stale module when lib was built in the same build'
assert withLib.contains('soliscode-performance: performance-stale-module-bench: measured 1 cases') : 'the gate did not measure bench with -am'
