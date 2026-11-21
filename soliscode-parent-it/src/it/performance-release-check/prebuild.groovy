// The project a git repository of its own, and a passed full run record of each module on its commit, with this
// machine's real key (design.md, sections 12.2 and 12.5); since #33, then a second commit that changes a test source,
// alpha's POM and a baseline of beta's the baseline goal stamped from beta's run, which counts for neither (D-23,
// section 12.8)
evaluate(new File(itLib, 'performance-git.groovy'))
evaluate(new File(itLib, 'performance-records.groovy'))
performanceRecord('alpha', [:])
performanceRecord('beta', [:])
def test = new File(basedir, 'alpha/src/test/java/com/soliscode/it/AlphaBenchmark.java')
test.parentFile.mkdirs()
test.text = 'package com.soliscode.it;\n\n/// A benchmark added after the record.\nclass AlphaBenchmark {\n}\n'
def pom = new File(basedir, 'alpha/pom.xml')
pom.text = pom.text + '<!-- changed after the record -->\n'
def baseline = new File(basedir, 'beta/src/performance/baselines/beta-host.json')
baseline.parentFile.mkdirs()
baseline.text = '{}\n'
performanceStamp('beta', 'beta-1', 'beta/src/performance/baselines/beta-host.json')
performanceGit(['add', '-A'])
performanceGit(['commit', '-q', '-m', 'A test source, a POM and a stamped baseline after the records'])
return true
