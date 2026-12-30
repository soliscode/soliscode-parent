// A new major version may break the API (#51).
def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS')
assert log =~ /\(soliscode-api-compatibility\) @ api-release ---\s+(?:\[INFO\] Download(?:ing|ed) [^\n]*\s+)*+\[INFO\] japicmp skipped/ : 'the gate was not skipped'
true
