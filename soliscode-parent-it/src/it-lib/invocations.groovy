// Added in #43: the invoker writes every invocation of a project to one build.log; this splits it where each build
// starts (Maven's "Scanning for projects..."), so that a verify.groovy checks each invocation's own part, with its
// outcome and the errors Maven prints after it (docs/design/reference/categories.md, section 6). A verify.groovy
// evaluates it, with basedir bound; it leaves splitInvocations bound: the parts in order.
splitInvocations = {
    def parts = []
    def current = null
    new File(basedir, 'build.log').eachLine { line ->
        if (line ==~ /^\[INFO\] Scanning for projects\.\.\.$/) {
            if (current != null) {
                parts << current.toString()
            }
            current = new StringBuilder()
        }
        current?.append(line)?.append('\n')
    }
    if (current != null) {
        parts << current.toString()
    }
    parts
}
