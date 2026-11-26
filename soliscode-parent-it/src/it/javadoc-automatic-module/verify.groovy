// The Javadoc gate passed in each module (#42), and the site's reports printed no warning. squares names its module in its jar's manifest and has no
// module-info.java: the gate documented it on the class path, so {@inheritDoc} found the methods it overrides in
// shapes' jar. circles has a module-info.java: the gate documented it as a module.
def log = new File(basedir, 'build.log').text

for (module in ['shapes', 'squares', 'circles']) {
  assert log.contains("(soliscode-javadoc) @ javadoc-automatic-module-$module ---") : "the Javadoc gate did not run in $module"
}
// shapes is in "shapes module": the source path the gate adds is quoted, and javadoc ran there with no error
assert !(log =~ /No source files for package|error: (?i:invalid flag|illegal package name|file not found)/) : 'javadoc split a path at its space'
assert new File(basedir, 'shapes module/target/reports/apidocs/com/soliscode/it/shapes/Shape.html').exists() : 'the gate did not document shapes'
def manifest = new java.util.jar.JarFile(new File(basedir, 'squares/target/javadoc-automatic-module-squares-1.jar')).manifest
assert manifest.mainAttributes.getValue('Automatic-Module-Name') == 'com.soliscode.it.squares' : "squares' jar names no module"

// javadoc's options file is deleted after a run that passes, so its output says which mode it ran in: a module
// documented as a module is written under a directory named after the module, beside its module-summary.html.
def apidocs = { String module -> new File(basedir, "$module/target/reports/apidocs") }
assert new File(apidocs('squares'), 'com/soliscode/it/squares/Square.Builder.html').exists() : 'squares was not documented on the class path'
assert !new File(apidocs('squares'), 'com.soliscode.it.squares').exists() : 'squares was documented as a module'
assert new File(apidocs('circles'), 'com.soliscode.it.circles/module-summary.html').exists() : 'circles was not documented as a module'
assert new File(apidocs('circles'), 'com.soliscode.it.circles/com/soliscode/it/circles/Circle.html').exists() : 'the gate did not document Circle'

// The site's reports, on the class path too: the aggregate in the root, which scripts/publish-javadoc.sh publishes,
// and squares' own; circles' own report is a module's.
def site = { String module -> new File(basedir, "$module/target/site/en/apidocs") }
assert new File(site('.'), 'com/soliscode/it/squares/Square.Builder.html').exists() : 'the aggregate did not document squares on the class path'
assert new File(site('.'), 'com/soliscode/it/circles/Circle.html').exists() : 'the aggregate did not document circles'
assert new File(site('squares'), 'com/soliscode/it/squares/Square.Builder.html').exists() : "squares' report is not on the class path"
assert new File(site('circles'), 'com.soliscode.it.circles/module-summary.html').exists() : "circles' report is not a module's"
assert log.contains('javadoc:3.12.0:aggregate') : 'the aggregate report did not run'

assert !log.contains('@inheritDoc used but') : 'javadoc found no overridden method for an {@inheritDoc}'
assert !(log =~ /\.java:\d+: warning:/) : 'Javadoc reported a warning'
assert log.contains('BUILD SUCCESS')
