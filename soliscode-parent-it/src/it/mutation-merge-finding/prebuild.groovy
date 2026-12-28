// The project a git repository of its own, on a branch that adds Added and its test to main (#48): they are left out of
// the first commit, and new files not yet committed on the branch, which the gate counts as changed.
def added = ['core/src/main/java/com/soliscode/it/Added.java', 'core/src/test/java/com/soliscode/it/AddedTest.java']
    .collectEntries { [new File(basedir, it), new File(basedir, it).text] }
added.keySet().each { assert it.delete() }
evaluate(new File(itLib, 'performance-git.groovy'))
performanceGit(['checkout', '-q', '-b', 'task'])
added.each { file, text -> file.text = text }
return true
