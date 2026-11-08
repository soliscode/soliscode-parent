// A THIRD-PARTY.txt newer than pom.xml, as a build without clean leaves one: without the parent's force, the
// plugin would take it as up to date and skip the check, so the build would pass.
def file = new File(basedir, 'target/generated-sources/license/THIRD-PARTY.txt')
file.parentFile.mkdirs()
file.text = 'Lists of 0 third-party dependencies.\n'
file.lastModified = new File(basedir, 'pom.xml').lastModified() + 60000
return true
