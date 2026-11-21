// Added in #28: the release check's projects' hook (docs/design/performance/design.md, sections 12.2 and 12.5). It
// runs host-key in the cloned project, in a build of its own with the settings the invoker gives the project's own
// build (src/it/settings.xml, its @localRepositoryUrl@ filled in as the invoker fills it) and the test repository, so
// that each module's key is this machine's real one; then writes run records with it into the project's own git
// directory, as a release would find them. A prebuild.groovy evaluates it after performance-git.groovy, with basedir,
// itLib, localRepositoryPath, outerRepository and gateVersion bound; it leaves performanceRecord bound.
import groovy.json.JsonOutput
import groovy.json.JsonSlurper

def target = new File(basedir, 'target')
target.mkdirs()
def settings = new File(target, 'hook-settings.xml')
settings.text = new File(itLib, '../it/settings.xml').text.replace('@localRepositoryUrl@',
    new File(outerRepository).toURI().toString())
def log = new File(target, 'hook-host-key.log')
def mvn = new File(System.getProperty('maven.home'), 'bin/mvn')
def builder = new ProcessBuilder([mvn.path, '-B', '-s', settings.path, "-Dmaven.repo.local=${localRepositoryPath}".toString(),
    'soliscode-performance:host-key']).directory(basedir).redirectErrorStream(true).redirectOutput(log)
// the JVM the outer build runs on, so the key's JVM is the one the release check starts
builder.environment().put('JAVA_HOME', System.getProperty('java.home'))
def exit = builder.start().waitFor()
assert exit == 0 : "host-key failed in ${basedir} (exit ${exit}): see ${log}"

// Writes a run record of the module with its real key, a passed full run on HEAD unless the fields say otherwise
performanceRecord = { String module, Map fields ->
  def hostKey = new JsonSlurper().parse(new File(basedir, "${module}/target/soliscode-performance/host-key.json"))
  def record = [format: 1, id: "${module}-1", start: '2026-01-01T00:00:00Z', end: '2026-01-01T00:01:00Z',
                path: module, hostKey: hostKey.key, factors: hostKey.factors, filtered: false, overrides: [],
                outcome: 'PASSED', comparedForEveryMetric: true, plugin: gateVersion,
                commit: performanceGit(['rev-parse', 'HEAD']).trim(), clean: true, tree: null, fixtures: [],
                pom: 'pom.xml'] + fields
  def directory = new File(basedir, ".git/soliscode/performance/runs/${module}")
  directory.mkdirs()
  new File(directory, "${record.id}.json").text = JsonOutput.prettyPrint(JsonOutput.toJson(record)) + '\n'
}

// Added in #33: writes the baseline goal's stamp of the module's run for a file of the project, with the blob git gives
// the file as it is now (design.md, section 12.8)
performanceStamp = { String module, String run, String file ->
  def directory = new File(basedir, ".git/soliscode/performance/stamps/${module}")
  directory.mkdirs()
  def stamp = [format: 1, run: run, blobs: [(file): performanceGit(['hash-object', file]).trim()]]
  new File(directory, "${run}.json").text = JsonOutput.prettyPrint(JsonOutput.toJson(stamp)) + '\n'
}
