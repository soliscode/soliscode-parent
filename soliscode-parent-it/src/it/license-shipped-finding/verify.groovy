// Added in #19: the build failed on the shipped-scope check, after the whole licence gate passed: GPL-3.0-only,
// AGPL-3.0-only and GPL-2.0-only are OSI-approved but strong copyleft. The GPL-2.0-only warning lists license-dual
// beside license-gpl2, though license-dual passes on MIT. The full suite and the pre-merge category (-P soliscode-merge)
// each fail on it, each in its own part of the log (docs/design/reference/categories.md, section 6).
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 2 : "expected two builds, got ${parts.size()}"
parts.each { log ->
  assert log.contains('--- license:2.6.0:add-third-party (soliscode-license) @ license-shipped-finding ---') : 'the licence gate did not run'
  assert !log.contains('add-third-party (soliscode-license) on project') : 'the whole licence gate failed'
  assert log.contains('add-third-party (soliscode-license-shipped) on project license-shipped-finding: There are some forbidden licenses used') : 'the build did not fail on the shipped-scope check'
  assert log.contains("License: 'GPL-3.0-only' used by 1 dependencies") : 'the check did not refuse GPL-3.0-only'
  assert log.contains("License: 'AGPL-3.0-only' used by 1 dependencies") : 'the check did not refuse AGPL-3.0-only (runtime)'
  assert log.contains("License: 'GPL-2.0-only' used by 2 dependencies") : 'the check did not refuse GPL-2.0-only, listing license-gpl2 and license-dual'
  assert !log.contains('All files are up to date, skip goal execution.') : 'the plugin skipped the check (force)'
  assert log.contains('BUILD FAILURE')
}
// The report keeps the parent's name, THIRD-PARTY.txt, whatever license.thirdPartyFilename says (#19, decision 9)
def reports = new File(basedir, 'target/generated-sources/license')
assert new File(reports, 'THIRD-PARTY.txt').exists() : 'soliscode-license wrote no THIRD-PARTY.txt'
assert !new File(reports, 'THIRD-PARTY-mine.txt').exists() : "soliscode-license took the child's report name"
true
