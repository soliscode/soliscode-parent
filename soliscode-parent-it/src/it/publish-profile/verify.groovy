// The child's deploy with soliscode-publish passed every gate, built the sources and Javadoc jars, the Javadoc jar
// being the gate's own output, and staged them for the Portal; the profile's literals held against the command line
// (docs/design/reference/maven-central.md, section 7).
import java.util.zip.ZipFile

def log = new File(basedir, 'build.log').text
assert log.contains('BUILD SUCCESS') : 'the deploy failed'
['soliscode-guard-publish', 'soliscode-checkstyle', 'soliscode-javadoc', 'soliscode-coverage-check',
 'soliscode-license', 'soliscode-architecture', 'soliscode-publish-sources', 'soliscode-publish-javadoc',
 'soliscode-publish-sign', 'injected-central-publishing'].each {
  assert log.contains("(${it}) @ publish-profile ---") : "${it} did not run"
}
// The Javadoc jar is packaged at install, after the gate at verify
assert log.indexOf('(soliscode-javadoc) @ publish-profile ---') < log.indexOf('(soliscode-publish-javadoc) @ publish-profile ---')

def target = new File(basedir, 'target')
def sources = new File(target, 'publish-profile-1-sources.jar')
def javadoc = new File(target, 'publish-profile-1-javadoc.jar')
assert sources.exists() : 'no sources jar'
assert javadoc.exists() : 'no Javadoc jar'
def entries = { File jar -> new ZipFile(jar).withCloseable { z -> z.entries().collect { it.name }.findAll { !it.endsWith('/') } as Set } }
assert entries(sources).contains('com/soliscode/it/Greeter.java') : 'the sources jar lacks the main source'
def apidocs = new File(target, 'reports/apidocs')
def written = [] as Set
apidocs.eachFileRecurse(groovy.io.FileType.FILES) { written << apidocs.toPath().relativize(it.toPath()).toString().replace(File.separator, '/') }
def packaged = entries(javadoc).findAll { !it.startsWith('META-INF/') } as Set
assert written.contains('index.html') : 'the Javadoc gate wrote no index.html'
assert packaged == written : "the Javadoc jar is not the gate's output: ${(packaged - written) + (written - packaged)}"

// Staged for the Portal, not uploaded
def bundle = new File(target, 'central-publishing/central-bundle.zip')
assert bundle.exists() : 'no bundle was staged'
def staged = entries(bundle)
['publish-profile-1.pom', 'publish-profile-1.jar', 'publish-profile-1-sources.jar', 'publish-profile-1-javadoc.jar',
 // Added in #51: the SBOM
 'publish-profile-1-cyclonedx.json'].each {
  assert staged.contains("com/soliscode/it/publish-profile/1/${it}".toString()) : "the bundle lacks ${it}"
}
// Added in #51: it lists what the library brings to its users, and no test library; -Dcyclonedx.skipAttach had no effect
def sbom = new groovy.json.JsonSlurper().parse(new File(target, 'bom.json'))
assert sbom.bomFormat == 'CycloneDX' && sbom.metadata.component.name == 'publish-profile' : 'the SBOM is not this library\'s'
def listed = sbom.components*.name
assert listed.contains('commons-lang3') : "the SBOM lacks the runtime dependency: ${listed}"
assert !listed.any { it.startsWith('junit') } : "the SBOM lists a test library: ${listed}"
assert log.contains('Skipping the upload of the bundle') : 'the upload was not skipped'

// The literals held: the publish goal's configuration as -X logs it
assert log =~ /\(f\) autoPublish = false/ : 'autoPublish was not false'
assert log =~ /\(f\) waitForPublishCompletion = false/ : 'waitForPublishCompletion was not false'
assert log =~ /\(f\) waitUntil = validated/ : 'waitUntil was not validated'
assert !(log =~ /\(f\) autoPublish = true/)
true
