// The gate guard refused the legacyMode each module set against the parent's, the one change each makes (#42).
def log = new File(basedir, 'build.log').text

assert log =~ /soliscode-guard-javadoc-classpath\) on project guard-javadoc-legacy-mode-finding-classpath/ : 'the guard did not refuse legacyMode false without a module-info.java'
assert log.contains('sets legacyMode true there in a module without a module-info.java, and this project sets it false') : "the classpath module's message is missing"
assert log =~ /soliscode-guard-javadoc-module\) on project guard-javadoc-legacy-mode-finding-modular/ : 'the guard did not refuse legacyMode true with a module-info.java'
assert log.contains('sets legacyMode false there in a module with a module-info.java, and this project sets it true') : "the modular module's message is missing"
assert !(log =~ /\(soliscode-javadoc\) @ guard-javadoc-legacy-mode-finding-(classpath|modular) ---/) : 'the gate ran in a module'
assert log.contains('BUILD FAILURE')
