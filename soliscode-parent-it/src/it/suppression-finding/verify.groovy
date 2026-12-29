// Checkstyle refused each bad suppression once, at its line, and no good one (#50).
def log = new File(basedir, 'build.log').readLines()
def reported = { String file -> log.findAll { it.startsWith('[ERROR]') && it.contains(file + ':') && it.contains('[SuppressedBugPattern') }
    .collect { (it =~ /\.java:(\d+)/)[0][1] as int }.sort() }
assert reported('/main/java/com/soliscode/it/Forms.java') == [25, 29, 33, 37, 41, 45, 49, 53, 57, 61, 65, 69, 73, 77, 81, 85, 97, 101, 109, 117] : "in Forms.java: ${reported('/main/java/com/soliscode/it/Forms.java')}"
assert reported('OwnSuppressWarnings.java') == [9] : 'the declaration of an annotation of that name was not refused'
assert reported('Imports.java') == [8] : 'the import of SpotBugs\'s SuppressWarnings was not refused'
assert reported('Foreign.java') == [8] : 'the import of another library\'s SuppressWarnings was not refused'
assert reported('other/SuppressWarnings.java') == [9] : 'the declaration of another SuppressWarnings was not refused'
assert reported('FormsTest.java') == [12] : 'the rule did not run on test code'
assert log.any { it.contains('maven-checkstyle-plugin') && it.contains('(soliscode-checkstyle)') } : 'the build did not fail on Checkstyle'
true
