// Added in #26: makes a cloned performance project a git repository of its own (docs/design/performance/design.md,
// sections 12.2 and 12.3). The invoker clones the projects inside soliscode-parent's working copy, where git would
// answer for soliscode-parent; in a repository of its own, the project's tree is clean or dirty as it makes it. Git
// runs apart from the user's configuration, with fixed names and dates, so the commits are the same on every machine.
// A prebuild.groovy evaluates it, with basedir and itLib bound; it leaves performanceGit bound for a second commit.
def environment = [
    'GIT_CONFIG_GLOBAL': '/dev/null', 'GIT_CONFIG_NOSYSTEM': '1',
    'GIT_AUTHOR_NAME': 'soliscode-it', 'GIT_AUTHOR_EMAIL': 'it@soliscode.invalid',
    'GIT_COMMITTER_NAME': 'soliscode-it', 'GIT_COMMITTER_EMAIL': 'it@soliscode.invalid',
    'GIT_AUTHOR_DATE': '2026-01-01T00:00:00Z', 'GIT_COMMITTER_DATE': '2026-01-01T00:00:00Z']
performanceGit = { List<String> arguments ->
    def command = ['git', '-c', 'commit.gpgsign=false', '-c', 'core.hooksPath=/dev/null', '-c', 'init.defaultBranch=main'] + arguments
    def builder = new ProcessBuilder(command).directory(basedir).redirectErrorStream(true)
    // Added in #33: without the variables git sets for its hooks, which name the committing repository
    builder.environment().keySet().removeAll(['GIT_DIR', 'GIT_WORK_TREE', 'GIT_INDEX_FILE', 'GIT_COMMON_DIR',
        'GIT_OBJECT_DIRECTORY', 'GIT_ALTERNATE_OBJECT_DIRECTORIES', 'GIT_PREFIX', 'GIT_NAMESPACE'])
    builder.environment().putAll(environment)
    def process = builder.start()
    def output = process.inputStream.text
    assert process.waitFor() == 0 : "git ${arguments} failed in ${basedir}: ${output}"
    output
}
new File(basedir, '.gitignore').text = 'target/\nbuild.log\n.flattened-pom.xml\n'
performanceGit(['init', '-q'])
performanceGit(['add', '-A'])
performanceGit(['commit', '-q', '--allow-empty', '-m', 'The project as the invoker cloned it'])
