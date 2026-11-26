// The jar the system-scope dependency names: an empty one, written here so that no binary file is kept in the
// repository.
def jar = new File(basedir, 'lib/system-scoped.jar')
jar.parentFile.mkdirs()
new java.util.zip.ZipOutputStream(new FileOutputStream(jar)).withCloseable { zip ->
  zip.putNextEntry(new java.util.zip.ZipEntry('META-INF/'))
  zip.closeEntry()
}
return true
