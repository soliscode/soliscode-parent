// Each category ran its own integration tests, and a lighter one installed nothing (categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 7 : "expected seven builds, got ${parts.size()}"

def ran = { name ->
    def directory = new File(basedir, "target/markers/${name}")
    (directory.list() ?: []).toList().sort()
}
assert ran('merge') == ['UntaggedIT'] : "pre-merge ran ${ran('merge')}"
assert ran('plain') == ['ReleaseIT', 'UntaggedIT'] : "the full suite ran ${ran('plain')}"
assert ran('ondemand') == ['OnDemandIT', 'ReleaseIT', 'UntaggedIT'] : "on-demand ran ${ran('ondemand')}"
assert ran('iterate') == [] : "the iteration category ran ${ran('iterate')}"
assert ran('filtered') == ['ReleaseIT', 'UntaggedIT'] : "-Dgroups and -DexcludedGroups changed what ran: ${ran('filtered')}"

(0..4).each { assert parts[it].contains('BUILD SUCCESS') : "build ${it + 1} failed" }
assert parts[0].contains('(soliscode-integration-test) @ integration-test-categories') : 'Failsafe did not run'
assert !parts[3].contains('(soliscode-integration-test) @ integration-test-categories') : 'Failsafe ran in the iteration category'

// The pre-merge install failed on the refusal, and installed nothing
assert parts[5].contains('BUILD FAILURE')
assert parts[5].contains('This build ran the pre-merge category (-P soliscode-merge)') : 'the install was not refused'
assert !parts[5].contains('(default-install) @') : 'the install plugin ran'
assert !new File(localRepositoryPath, 'com/soliscode/it/integration-test-categories').exists() : 'the artifact was installed'
// Both lighter categories at once: refused by soliscode-guard-merge, before any test ran
assert parts[6].contains('BUILD FAILURE')
assert parts[6].contains('(soliscode-guard-merge)') && parts[6].contains('This build asks for both lighter categories') : 'both lighter categories were not refused'
assert ran('both') == [] : "tests ran under both lighter categories: ${ran('both')}"
true
