// The gate's run built the module through test-compile with the gates up to that phase, ran its two benchmarks in
// forks of their own with the module's options and no coverage agent, and read what they measured (#25); in a git
// repository of its own (#26); a real run, the host and the machine read, its quiet wait on the clock fixture (#27).
import groovy.json.JsonSlurper

def log = new File(basedir, 'build.log').text
def module = 'performance-run'

assert log.contains("--- enforcer:3.7.0:enforce (soliscode-guard-performance) @ $module ---") : 'the performance guard did not run'
assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run on the benchmarks'
assert log.contains("--- license:2.6.0:add-third-party (soliscode-license) @ $module ---") : 'the licence gate did not run'
assert log.contains("--- compiler:3.16.0:testCompile (default-testCompile) @ $module ---") : 'the benchmarks were not compiled'
assert log.contains(">>> soliscode-performance:") && log.contains(":run (default-cli) > test-compile @ $module >>>") : 'the gate did not fork test-compile'
assert log =~ /--- soliscode-performance:[^:]+:run \(default-cli\) @ performance-run ---/ : 'the gate did not run'
assert !log.contains('Tests run:') : 'the run ran tests'
assert !log.contains('jacoco:0.8.16:check') : 'the run reached the coverage check'

assert log.contains("soliscode-performance: $module: measured 2 cases; the runner's output is in ") : 'the gate did not measure both cases'
assert log =~ /com\.soliscode\.it\.ProbeBenchmark\.noop\[mode=avgt,threads=1\] score = [0-9.e+-]+ ± [0-9.e+-]+ ns \(5 samples\)/ : 'noop was not measured with five samples'
assert log =~ /com\.soliscode\.it\.ProbeBenchmark\.noop\[mode=avgt,threads=1\] gc\.alloc\.rate\.norm = / : 'the allocation bound did not turn the gc profiler on'
assert log =~ /com\.soliscode\.it\.ProbeBenchmark\.spin\[mode=avgt,threads=1\] score = / : 'spin was not measured'
assert !log.contains("JaCoCo's agent") : 'the runner had the coverage agent'
// a real run (#27): the host, the machine and the runner real, only the quiet wait's clock simulated. Passed, or not
// checked for what a real machine can be (noisy, as in a full verify's load or on battery; too-noisy cases; a window
// whose load was not measured; power not read; asleep), each cause named, never for the tree or overrides
assert log =~ /(?m)\[INFO\] soliscode-performance: $module: (PASSED|NOT CHECKED \(((noisy machine|load not measured|power not read: [a-z ,-]+|machine slept|too noisy: \d+ cases?)(, )?)+\))$/ : 'the real run was neither passed nor not checked for its machine alone'
assert log.contains("soliscode-performance: $module: this run reads the fixtures [clock]") : 'the clock fixture was not named'
assert log.contains("soliscode-performance: $module: com.soliscode.it.ProbeBenchmark.noop[mode=avgt,threads=1]: bound @AllocationBound(bytesPerOp = 0.5): passed") : 'the allocation bound was not checked'
assert log.contains('BUILD SUCCESS')

def raw = new File(basedir, 'target/soliscode-performance/raw')
def declarations = new JsonSlurper().parse(new File(raw, 'declarations.json'))
assert declarations.runner.coverageAgent == false : 'the runner had the coverage agent'
assert declarations.jvmOptions == ['-Xmx256m'] : 'the module\'s options did not reach the runner'
assert declarations.benchmarks*.name == ['com.soliscode.it.ProbeBenchmark.noop', 'com.soliscode.it.ProbeBenchmark.spin']
def noop = declarations.benchmarks[0]
assert noop.allocationBound == 0.5 : 'the allocation bound was not declared'
assert noop.settings.forks == 1 && noop.settings.measurementIterations == 5 && noop.settings.time == '50 ms' : 'the module\'s defaults were not used'
assert declarations.benchmarks[1].factors == [[reference: 'noop', max: 1000.0]] : 'the factor was not declared'
declarations.benchmarks.each { benchmark ->
  def result = new JsonSlurper().parse(new File(raw, benchmark.result))
  assert result.size() == 1
  assert result[0].jvmArgs.contains('-Xmx256m') : "the fork of ${benchmark.name} did not get the module's options"
  assert !result[0].jvmArgs.any { it.contains('jacoco') } : "the fork of ${benchmark.name} had the coverage agent"
  assert result[0].forks == 1
}

// the machine, really measured: the runner's windows, the readings before, during and after, the power read
def gate = new File(basedir, 'target/soliscode-performance')
def result = new JsonSlurper().parse(new File(new File(gate, new File(gate, 'latest').text.trim()), 'result.json'))
def load = new JsonSlurper().parse(new File(raw, 'load.json'))
assert load.tickRate > 0 && !load.windows.isEmpty() : 'the runner wrote no window'
load.windows.each { window -> assert window.measured || window.cause : "a window neither measured nor saying why: $window" }
assert result.machine.readings*.when.first() == 'before' && result.machine.readings*.when.last() == 'after'
assert result.machine.power.size() >= 3 : 'the power was not read before, at the start and at the end'
assert result.machine.wait.reason in ['quiet', 'stayed noisy', 'power not read'] : "the quiet wait: ${result.machine.wait}"
assert result.host.factors['cpu.model'] != 'unknown' && result.host.factors['cpu.logical'] != 'unknown' : 'the host was not read'
assert result.host.factors['cpu.set'] == 'none'
assert result.host.recorded['jvm.version'] && result.host.recorded['jvm.version'] != 'unknown' : 'the runner\'s version was not recorded'
assert result.cases.every { it.gc && it.gc != 'unknown' } : 'a case has no collector'
// the runner's own option for its native calls, never a fork's
assert declarations.runner.inputArguments.contains('--enable-native-access=ALL-UNNAMED')
declarations.benchmarks.each { benchmark ->
  def result1 = new JsonSlurper().parse(new File(raw, benchmark.result))
  assert !result1[0].jvmArgs.contains('--enable-native-access=ALL-UNNAMED') : "the fork of ${benchmark.name} had the runner's native access"
}
println "performance-run: windows ${load.windows.size()}, unmeasured ${load.windows.count { !it.measured }}, foreign ${load.windows*.foreignCores}, outcome ${result.outcome.value} ${result.outcome.causes}"
true
