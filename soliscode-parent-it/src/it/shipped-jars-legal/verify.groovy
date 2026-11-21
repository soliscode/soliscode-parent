// Each jar this repository ships carries the root's LICENSE.txt and NOTICE under META-INF, byte for byte, and
// soliscode-build-tools the UPL's text as well (#32). The jars are this build's, as the invoker installed them.
import java.util.jar.JarFile

def root = new File(basedir, '../../../..').canonicalFile
def repository = new File(localRepositoryPath.toString())
def legal = ['META-INF/LICENSE.txt': 'LICENSE.txt', 'META-INF/NOTICE': 'NOTICE']
def jars = [
    'soliscode-build-tools': legal + ['META-INF/licenses/UPL-1.0.txt': 'licenses/UPL-1.0.txt'],
    'soliscode-architecture': legal,
    'soliscode-performance-api': legal,
    'soliscode-performance-maven-plugin': legal,
]
jars.each { artifact, entries ->
    def file = new File(repository, "com/soliscode/${artifact}/${gateVersion}/${artifact}-${gateVersion}.jar")
    assert file.isFile() : "${artifact} is not in the test repository: ${file}"
    new JarFile(file).withCloseable { jar ->
        entries.each { entry, source ->
            def found = jar.getJarEntry(entry)
            assert found != null : "${artifact} has no ${entry}"
            def bytes = jar.getInputStream(found).bytes
            assert bytes == new File(root, source).bytes : "${artifact}'s ${entry} is not the root's ${source}"
        }
    }
}
true
