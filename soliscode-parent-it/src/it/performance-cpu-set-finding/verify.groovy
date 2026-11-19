// a cpuSet that is not a CPU list is a configuration error, before the plan, the quiet wait or any launch (#27).
def log = new File(basedir, 'build.log').text
def gate = 'soliscode-performance: performance-cpu-set-finding: '
assert log.contains(gate + 'configuration error: the cpuSet two-five is not a CPU list as taskset -c takes it, such as 2-5 or 0,2,4-7') : 'the cpuSet was not refused'
assert !log.contains('waiting for a quiet machine') && !new File(basedir, 'target/soliscode-performance/raw-plan').exists() : 'something ran before the refusal'
assert log.contains('BUILD FAILURE')
true
