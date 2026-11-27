// Added in #19: both licence executions ran and passed. The shipped one listed the two shipped dependencies, license-cpe
// under the Classpath exception's own id and license-dual, allowed on MIT; it left out license-gpl (test) and
// license-agpl (provided), which the whole gate lists with the others.
def log = new File(basedir, 'build.log').text

assert log.contains('--- license:2.6.0:add-third-party (soliscode-license) @ license-shipped ---') : 'the licence gate did not run'
assert log.contains('--- license:2.6.0:add-third-party (soliscode-license-shipped) @ license-shipped ---') : 'the shipped-scope check did not run'
assert log =~ /License: 'GPL-2\.0-only' for '.*license-dual.*' is OK since it is also licensed under 'MIT'/ : 'license-dual was not allowed on MIT'

def lines = { name -> new File(basedir, "target/generated-sources/license/$name").readLines() }
def line = { list, artifact -> list.find { it.contains("(com.soliscode.it:$artifact:1 ") || it.contains("(com.soliscode.it:$artifact:1)") } }

def shipped = lines('THIRD-PARTY-shipped.txt')
def cpe = line(shipped, 'license-cpe')
assert cpe?.trim()?.startsWith('(GPL-2.0-only WITH Classpath-exception-2.0) ') : "license-cpe was not given the Classpath exception's id: $cpe"
assert line(shipped, 'license-dual')?.contains('(MIT)') : 'the shipped list did not list license-dual under MIT'
['license-gpl', 'license-agpl'].each { assert line(shipped, it) == null : "the shipped list listed $it, which is not shipped" }

def all = lines('THIRD-PARTY.txt')
['license-cpe', 'license-dual', 'license-gpl', 'license-agpl'].each { assert line(all, it) != null : "the licence gate did not list $it" }
assert !new File(basedir, 'target/classes/THIRD-PARTY-shipped.txt').exists() : 'THIRD-PARTY-shipped.txt went into the jar'
// The bundle copy, which license.generateBundle asks for, is soliscode-license's list of every scope, not the shipped one
def bundle = new File(basedir, 'target/generated-sources/license/META-INF/license-shipped-THIRD-PARTY.txt')
assert bundle.exists() : 'no bundle copy was written'
assert line(bundle.readLines(), 'license-gpl') != null : 'the shipped check replaced the bundle copy'
assert log.contains('BUILD SUCCESS')
