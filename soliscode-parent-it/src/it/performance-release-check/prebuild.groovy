// The project a git repository of its own, and a passed full run record of each module on its commit, with this
// machine's real key (design.md, sections 12.2 and 12.5)
evaluate(new File(itLib, 'performance-git.groovy'))
evaluate(new File(itLib, 'performance-records.groovy'))
performanceRecord('alpha', [:])
performanceRecord('beta', [:])
return true
