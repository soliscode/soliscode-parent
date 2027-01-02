// The gate guard refused each module's processor path, argument file or text, naming it, and no other rule failed (#58). What
// Maven prints after a module's "Failed to execute goal" line is the guard's message.
def log = new File(basedir, 'build.log').text
def path = 'has a processor path in its compiler arguments (-processorpath, --processor-path or --processor-module-path)'
def file = 'has an argument file (@file) in its compiler arguments'
def text = 'has text directly in compilerArgs'
def modules = [
    'single-dash': path, 'double-dash': path, 'double-dash-equals': path, 'default-value': path, 'module-path': path,
    'compiler-argument': path, 'arguments-name': path, 'arguments-value': path, 'arguments-properties': path,
    'file-compiler-args': file, 'file-compiler-argument': file,
    'text': text, 'text-plugin-level': text
]
def failures = log.split(/\[ERROR\] Failed to execute goal /).drop(1)
assert failures.size() == modules.size() : "${failures.size()} modules failed, not ${modules.size()}"
modules.each { module, message ->
    def failure = failures.find { it.contains(" on project ${module}:") }
    assert failure != null : "${module} passed"
    assert failure.contains("(soliscode-guard-error-prone) on project ${module}:") : "${module} did not fail on the ErrorProne guard"
    assert failure.contains("The ErrorProne gate's execution default-compile ${message}") : "no message for ${module}"
    assert failure.findAll(/Rule \d+: .* failed with message:/).size() == 1 : "${module} failed on other rules too"
}
true
