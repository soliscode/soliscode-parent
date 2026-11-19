// The project a git repository of its own, its tree clean (design.md, section 12.3), then dirtied by a file of its own
evaluate(new File(itLib, 'performance-git.groovy'))
new File(basedir, 'notes.txt').text = 'a change after the commit\n'
return true
