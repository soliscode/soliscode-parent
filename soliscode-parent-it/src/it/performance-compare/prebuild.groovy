// The project a git repository of its own, so that a run record written by mistake would be in its own .git
// (design.md, section 12.6)
evaluate(new File(itLib, 'performance-git.groovy'))
return true
