// The version of the application. CHANGELOG.md, the release notes and the tag must agree with it.
allprojects {
    group = "fi.jspit"
    version = "0.1.0"
}

/** Every library that is given to users must be in THIRD-PARTY-NOTICES.txt with its version, and nothing more. */
abstract class CheckLicences : DefaultTask() {
    @get:Input abstract val libraries: SetProperty<String>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val notices: RegularFileProperty

    @TaskAction
    fun check() {
        val listed = notices.get().asFile.readLines().filter { Regex("[a-z][\\w.-]+:[\\w.-]+:[\\w.-]+").matches(it) }.toSet()
        val used = libraries.get()
        if (listed != used) throw GradleException("THIRD-PARTY-NOTICES.txt differs. Missing: ${used - listed}. Not used: ${listed - used}.")
        logger.lifecycle("${used.size} libraries are in THIRD-PARTY-NOTICES.txt")
    }
}

val shipped = configurations.create("shipped")
dependencies { shipped(project(":desktop")) { targetConfiguration = "shipped" } }

tasks.register<CheckLicences>("checkLicences") {
    group = "verification"
    description = "Compares the libraries with THIRD-PARTY-NOTICES.txt"
    notices = layout.projectDirectory.file("THIRD-PARTY-NOTICES.txt")
    libraries = shipped.incoming.resolutionResult.rootComponent.map { root ->
        val seen = mutableSetOf<ModuleComponentIdentifier>()
        val open = ArrayDeque(listOf(root))
        val done = mutableSetOf<ComponentIdentifier>()
        while (open.isNotEmpty()) {
            val c = open.removeFirst()
            if (!done.add(c.id)) continue
            (c.id as? ModuleComponentIdentifier)?.let(seen::add)
            c.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { open.add(it.selected) }
        }
        seen.map { it.toString() }.toSet()
    }
}
