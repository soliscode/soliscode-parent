// The gates' build ran every gate and no benchmark; the second build ran the benchmark, without the coverage agent.
// The invoker writes both builds to one build.log, so the first build's tests are read from Surefire's reports.
def log = new File(basedir, 'build.log').text

assert log.contains('You have 0 Checkstyle violations.') : 'Checkstyle did not run'
assert log.contains('--- license:2.6.0:add-third-party (soliscode-license) @ benchmark-test-sources ---') : 'the licence gate did not run'
assert log.contains('All coverage checks have been met.') : 'the coverage check did not run'
assert new File(basedir, 'target/reports/apidocs/index.html').exists() : 'Javadoc did not run'
def architecture = new File(basedir, 'target/surefire-reports/TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml')
assert architecture.exists() : 'the architecture gate did not run'
assert architecture.text.contains('tests="8" errors="0" skipped="0" failures="0"') : 'the architecture gate did not run its eight rules, or one failed'

// JMH's licence was checked at test scope
def thirdParty = new File(basedir, 'target/generated-sources/license/THIRD-PARTY.txt')
assert thirdParty.text.contains('org.openjdk.jmh:jmh-core:1.37') : 'the licence gate did not check jmh-core'

// The processor ran on the test sources alone
assert new File(basedir, 'target/test-classes/META-INF/BenchmarkList').text.contains('com.soliscode.it.GreeterBenchmark') : 'JMH wrote no BenchmarkList'
def generated = new File(basedir, 'target/test-classes/com/soliscode/it/jmh_generated')
assert generated.listFiles().any { it.name.startsWith('GreeterBenchmark_greet_jmhTest') } : 'JMH generated no classes'
assert !new File(basedir, 'target/classes/com/soliscode/it/jmh_generated').exists() : 'JMH classes went into main'
assert !new File(basedir, 'target/classes/META-INF/BenchmarkList').exists() : 'a BenchmarkList went into main'

// The gates' test run ran the JUnit test and no benchmark: Surefire's reports name GreeterTest and the
// architecture gate's class alone, and none of JMH's *_jmhTest classes
def reports = new File(basedir, 'target/surefire-reports').listFiles().findAll { it.name.startsWith('TEST-') && it.name.endsWith('.xml') }*.name.sort()
assert reports == ['TEST-com.soliscode.architecture.SolisCodeArchitectureTest.xml', 'TEST-com.soliscode.it.GreeterTest.xml'] : "Surefire ran other classes: $reports"
assert new File(basedir, 'target/surefire-reports/TEST-com.soliscode.it.GreeterTest.xml').text.contains('tests="1" errors="0" skipped="0" failures="0"') : 'the JUnit test did not run'

// The gates' build, up to its BUILD SUCCESS, ran no benchmark: neither the execution nor any JMH output
def verifyEnd = log.indexOf('BUILD SUCCESS')
assert verifyEnd >= 0 : 'the gates build failed'
def gatesBuild = log.substring(0, verifyEnd)
assert !gatesBuild.contains('soliscode-benchmark') : 'the gates build ran the benchmark execution'
assert !gatesBuild.contains('# Benchmark:') && !gatesBuild.contains('# Run complete') : 'the gates build ran JMH'

// The second build ran the benchmark on its own command, as jmh.args asked, and measured it, in a JVM without
// JaCoCo's agent. -foe true makes a benchmark error fail the run, so Run complete means a measured result.
def benchmarkLog = log.substring(verifyEnd + 'BUILD SUCCESS'.length())
def benchmarkRun = benchmarkLog.indexOf('--- exec:3.7.0:exec (soliscode-benchmark) @ benchmark-test-sources ---')
assert benchmarkRun >= 0 : 'the benchmark run did not start after the gates build'
def jmh = benchmarkLog.substring(benchmarkRun)
assert jmh.contains('# Benchmark: com.soliscode.it.GreeterBenchmark.greet') : 'JMH did not run GreeterBenchmark.greet'
assert jmh.contains('# Warmup: <none>') : 'jmh.args did not reach JMH (warmup)'
assert jmh.contains('# Measurement: 1 iterations, 100 ms each') : 'jmh.args did not reach JMH (measurement)'
assert jmh.contains('# Fork: 1 of 1') : 'jmh.args did not reach JMH (forks)'
assert jmh.contains('# VM options: <none>') : 'the benchmark JVM had options, the coverage agent perhaps'
assert !jmh.contains('jacoco') : 'JaCoCo appears in the benchmark run'
assert jmh.contains('# Run complete.') : 'JMH did not complete'
assert jmh =~ /(?m)^GreeterBenchmark\.greet\s+thrpt\s+[0-9.]+\s+ops\/s/ : 'JMH measured no result for GreeterBenchmark.greet'
assert jmh.contains('BUILD SUCCESS') : 'the benchmark run failed'
