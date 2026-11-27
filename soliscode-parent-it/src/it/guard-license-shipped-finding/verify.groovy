// Added in #19: the gate guard refused the one change each module makes to soliscode-license-shipped, each with its own
// message, and the shipped-scope check ran in none of them.
def log = new File(basedir, 'build.log').text

// The error block Maven prints at the end for one module: from its "on project" line to the next module's
def block = { module ->
  def start = log.indexOf("(soliscode-guard-license) on project guard-license-shipped-finding-${module}:")
  assert start >= 0 : "the guard did not fail the ${module} module"
  def next = log.indexOf('[ERROR] Failed to execute goal', start + 1)
  log.substring(start, next < 0 ? log.length() : next)
}
['list', 'scopes', 'filename'].each { module ->
  def text = block(module)
  assert text.contains("The licence gate's execution soliscode-license-shipped was changed") : "the guard did not refuse the ${module} module's change"
  assert !text.contains('was moved out of its phase') : "the ${module} module failed on the phase too"
}
def phase = block('phase')
assert phase.contains("The licence gate's execution soliscode-license-shipped was moved out of its phase") : 'the guard did not refuse the phase none'
assert !phase.contains('soliscode-license-shipped was changed') : 'the phase module failed on its configuration too'
assert !log.contains('(soliscode-license-shipped) @') : 'the shipped-scope check ran'
assert log.contains('BUILD FAILURE')
