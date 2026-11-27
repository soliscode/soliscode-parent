// A THIRD-PARTY-shipped.txt newer than pom.xml, as a build without clean leaves one: without the parent's force, the
// shipped-scope check would take it as up to date and skip, so the build would pass.
def file = new File(basedir, 'target/generated-sources/license/THIRD-PARTY-shipped.txt')
file.parentFile.mkdirs()
file.text = 'Lists of 0 third-party dependencies.\n'
file.lastModified = new File(basedir, 'pom.xml').lastModified() + 60000
return true
