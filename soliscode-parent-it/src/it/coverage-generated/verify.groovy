// The module's generated classes, which no test runs, were compiled and left out of the coverage gate, its
// report and the site's report; the hand-written benchmark was measured, and met the 0.90 floor alone (#11).
def log = new File(basedir, 'build.log').text

['target/classes/com/soliscode/it/jmh_generated', 'target/classes/com/soliscode/it/codec/sbe/generated',
 'target/classes/com/soliscode/it/artiogen'].each { dir ->
    def classes = new File(basedir, dir)
    assert classes.isDirectory() && classes.list().length > 0 : "no generated classes in ${dir}"
}

// verify's report and the site's: the hand-written class alone, so that an exclude that matched every class,
// which leaves an empty bundle that passes any floor, fails here
['target/site/jacoco', 'target/site/en/jacoco'].each { dir ->
    def csv = new File(basedir, "${dir}/jacoco.csv")
    assert csv.exists() : "no JaCoCo report in ${dir}"
    def rows = csv.readLines().drop(1)
    assert rows.size() == 1 && rows[0].startsWith('coverage-generated,com.soliscode.it,GreetingBenchmark,') : "the report in ${dir} measured other classes: ${rows}"
    ['com.soliscode.it.jmh_generated', 'com.soliscode.it.codec.sbe.generated', 'com.soliscode.it.artiogen'].each { pkg ->
        assert !new File(basedir, "${dir}/${pkg}").exists() : "the report in ${dir} has ${pkg}"
    }
}

assert log.contains('(soliscode-coverage-check) @ coverage-generated ---') : 'the coverage check did not run'
assert log.contains('All coverage checks have been met.') : 'the coverage check was not met'
assert log.contains('BUILD SUCCESS')
