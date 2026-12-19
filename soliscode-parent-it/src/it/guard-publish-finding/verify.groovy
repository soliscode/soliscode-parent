// The profile's guard refused the child's own autoPublish, and nothing was staged (#45)
def log = new File(basedir, 'build.log').text
assert log =~ /soliscode-guard-publish\) on project guard-publish-finding/ : 'the guard did not refuse autoPublish true'
assert log.contains('soliscode-parent fixes autoPublish false, waitForPublishCompletion false and waitUntil validated, each once') : 'the message is missing'
assert !log.contains('(injected-central-publishing) @ guard-publish-finding') : 'the publish goal ran'
assert !new File(basedir, 'target/central-publishing').exists() : 'a bundle was staged'
assert log.contains('BUILD FAILURE')
