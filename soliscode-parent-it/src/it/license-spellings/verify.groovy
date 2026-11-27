// The licence gate ran and allowed the four spellings, each mapped to its own identifier: the line THIRD-PARTY.txt
// writes for each artifact starts with the licence it was given. Since #19, JMH's spelling has the Classpath exception's
// own id.
def log = new File(basedir, 'build.log').text

assert log.contains('--- license:2.6.0:add-third-party (soliscode-license) @ license-spellings ---') : 'the licence gate did not run'

def lines = new File(basedir, 'target/generated-sources/license/THIRD-PARTY.txt').readLines()
['com.soliscode.it:license-apache:1': '(Apache-2.0)', 'com.soliscode.it:license-go:1': '(BSD-3-Clause)',
  'com.soliscode.it:license-jmh:1': '(GPL-2.0-only WITH Classpath-exception-2.0)', 'com.soliscode.it:license-oshi:1': '(MIT)'].each { artifact, licence ->
  def line = lines.find { it.contains("($artifact ") || it.contains("($artifact)") }
  assert line != null : "the licence gate did not list $artifact"
  assert line.trim().startsWith("$licence ") : "$artifact was not given $licence: $line"
}
assert log.contains('BUILD SUCCESS')
