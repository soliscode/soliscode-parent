// The profile's guard refused a publish execution of the child's own, and one that reuses the participant's id with
// autoPublish true (#45)
def log = new File(basedir, 'build.log').text
assert log =~ /soliscode-guard-publish\) on project guard-publish-execution-finding-own-execution/ : 'the guard did not refuse an execution of its own id'
assert log.contains('The publishing plugin has an execution of this project') : "the own execution's message is missing"
assert log =~ /soliscode-guard-publish\) on project guard-publish-execution-finding-reused-id/ : 'the guard did not refuse the reused id'
assert log.contains('The publishing plugin\'s execution injected-central-publishing was changed by this project') : "the reused id's message is missing"
assert !(log =~ /\((my-publish|injected-central-publishing)\) @ guard-publish-execution-finding-/) : 'a publish goal ran'
assert log.contains('BUILD FAILURE')
