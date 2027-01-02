// The gate guard refused each module's second entry, naming its artifact, and no other rule failed (#57). What Maven
// prints after a module's "Failed to execute goal" line is the guard's message.
def log = new File(basedir, 'build.log').text
def forms = ['appended', 'artifact-first', 'version-first', 'item-name', 'attribute', 'unusual']
def artifacts = ['core': 'com.google.errorprone:error_prone_core', 'nullaway': 'com.uber.nullaway:nullaway']
def failures = log.split(/\[ERROR\] Failed to execute goal /).drop(1)
assert failures.size() == forms.size() * artifacts.size() : "${failures.size()} modules failed, not ${forms.size() * artifacts.size()}"
artifacts.each { name, artifact ->
    forms.each { form ->
        def module = "${name}-${form}"
        def failure = failures.find { it.contains(" on project ${module}:") }
        assert failure != null : "${module} passed"
        assert failure.contains("(soliscode-guard-error-prone) on project ${module}:") : "${module} did not fail on the ErrorProne guard"
        assert failure.contains("execution default-compile has a second entry of ${artifact} in annotationProcessorPaths") :
            "no message for ${module}"
        assert failure.findAll(/Rule \d+: .* failed with message:/).size() == 1 : "${module} failed on other rules too"
    }
}
true
