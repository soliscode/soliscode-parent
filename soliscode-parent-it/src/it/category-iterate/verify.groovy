// The iteration category ran the gates it keeps and none of those it leaves to a merge, so passed despite their
// findings; it installed nothing; and the full suite failed on the enforcer (categories.md, sections 2.1 and 6).
// Invocation 1 fails too if the category profiles lose their place after the gates' profiles in the parent.
evaluate(new File(itLib, 'invocations.groovy'))
def parts = splitInvocations()
assert parts.size() == 4 : "expected four builds, got ${parts.size()}"
def ran = { part, id -> part.contains("(${id}) @ category-iterate ---") }

def iterate = parts[0]
assert iterate.contains('BUILD SUCCESS') : 'the iteration category failed'
['soliscode-guard-iterate', 'soliscode-enforcer-iterate', 'soliscode-guard-checkstyle', 'soliscode-checkstyle',
 'soliscode-guard-error-prone', 'default-compile', 'default-test'].each {
  assert ran(iterate, it) : "the iteration category did not run ${it}"
}
['soliscode-guard', 'soliscode-enforcer', 'soliscode-guard-coverage', 'soliscode-coverage-minimum',
 'soliscode-coverage-report', 'soliscode-coverage-check', 'soliscode-guard-license', 'soliscode-license',
 'soliscode-license-shipped', 'soliscode-guard-mutation', 'soliscode-guard-mutation-full',
 'soliscode-mutation-minimum', 'soliscode-mutation', 'soliscode-guard-dependency-analysis',
 'soliscode-dependency-analysis', 'soliscode-guard-spotbugs', 'soliscode-spotbugs',
 'soliscode-api-baseline', 'soliscode-guard-api-compatibility', 'soliscode-api-version', 'soliscode-api-unreleased',
 'soliscode-api-compatibility', 'soliscode-guard-architecture', 'soliscode-architecture', 'soliscode-guard-javadoc-classpath', 'soliscode-javadoc',
 'soliscode-integration-test'].each {
  assert !ran(iterate, it) : "the iteration category ran ${it}"
}

def install = parts[1]
assert install.contains('BUILD FAILURE')
assert install.contains('This build ran the iteration category (-P soliscode-iterate)') : 'the install was not refused'
assert !ran(install, 'default-install') : 'the install plugin ran'
assert !new File(localRepositoryPath, 'com/soliscode/it/category-iterate').exists() : 'the artifact was installed'

def full = parts[2]
assert full.contains('BUILD FAILURE')
assert full.contains('A system-scope dependency is not allowed') : 'the full suite did not fail on the enforcer'

// Added in #45: the deploy with soliscode-publish in the iteration category was refused at install, before the upload
def publish = parts[3]
assert publish.contains('BUILD FAILURE')
assert publish.contains('This build ran the iteration category (-P soliscode-iterate)') : 'the deploy was not refused'
assert !ran(publish, 'injected-central-publishing') : 'the publish goal ran'
assert !new File(basedir, 'target/central-publishing').exists() : 'a bundle was staged'
true
